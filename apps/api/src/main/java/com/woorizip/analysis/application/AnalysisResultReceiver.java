package com.woorizip.analysis.application;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.woorizip.analysis.domain.AnalysisErrorKind;
import com.woorizip.analysis.domain.AnalysisJob;
import com.woorizip.analysis.domain.AnalysisJobRepository;
import com.woorizip.analysis.domain.AnalysisJobRepository.JobOwner;
import com.woorizip.analysis.domain.AnalysisStage;
import com.woorizip.answer.domain.Answer;
import com.woorizip.answer.domain.VideoFiles;
import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ApiProblem;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.infra.storage.VideoStorage;
import com.woorizip.notification.application.PushNotifications;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 워커가 보고한 분석 결과를 받아 답변에 반영한다 (ADR 0004, 03-architecture 5장, docs/plans/answers.md "PR 4-2").
 *
 * <p>작업이 처리 중이고 보고한 시도 번호가 지금 시도 번호와 같을 때만 받는다. 영구 실패는 바로 끝내고, 일시적 실패는
 * 재시도가 남았으면 이 시도의 결과를 저장하지 않고 다시 넘긴다. 끝나면 마지막 시도에서 성공한 단계의 결과를 답변에
 * 반영한다. 답변을 바꾸므로 lease 만료와 같이 답변 잠금을 먼저 잡고 작업 행을 잠근다.
 */
@Service
public class AnalysisResultReceiver {

	static final int TITLE_MAX_LENGTH = 100;

	static final int SUMMARY_MAX_LENGTH = 2000;

	static final int PROMPT_VERSION_MAX_LENGTH = 50;

	private final AnalysisJobRepository jobs;

	private final VideoStorage storage;

	private final AdvisoryLocks locks;

	private final PushNotifications notifications;

	private final TransactionTemplate transaction;

	private final Clock clock;

	AnalysisResultReceiver(AnalysisJobRepository jobs, VideoStorage storage, AdvisoryLocks locks,
			PushNotifications notifications, TransactionTemplate transaction, Clock clock) {
		this.jobs = jobs;
		this.storage = storage;
		this.locks = locks;
		this.notifications = notifications;
		this.transaction = transaction;
		this.clock = clock;
	}

	public void receive(long jobId, AnalysisReport report) {
		validate(report);
		// 지난 시도의 결과에 S3 확인을 하지 않게 먼저 본다. 받을지는 잠금을 잡은 뒤 다시 확인한다.
		String videoKey = this.transaction.execute(status -> {
			AnalysisJob job = this.jobs.findById(jobId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
			if (!job.accepts(report.attempt())) {
				throw new ApiException(ErrorCode.ANALYSIS_RESULT_REJECTED);
			}
			return job.getVideoKey();
		});
		Map<AnalysisStage, StageReport> stages = withUploadedFilesChecked(videoKey, report.stages());
		this.transaction.executeWithoutResult(status -> apply(jobId, report, stages, videoKey));
	}

	private void apply(long jobId, AnalysisReport report, Map<AnalysisStage, StageReport> stages, String videoKey) {
		JobOwner owner = this.jobs.findOwner(jobId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
		this.locks.lockForTransaction(Answer.lockName(owner.getMemberId(), owner.getFamilyQuestionId()));
		// 잠금을 기다리는 동안 lease가 만료됐거나, 다시 찍기로 취소됐거나, 답변이 지워졌을 수 있어 다시 본다.
		AnalysisJob job = this.jobs.lockById(jobId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
		if (!job.accepts(report.attempt())) {
			throw new ApiException(ErrorCode.ANALYSIS_RESULT_REJECTED);
		}
		Instant now = this.clock.instant();
		job.recordVersions(report.modelVersions(), report.promptVersion());
		List<String> failures = failuresOf(stages);
		boolean permanent = stages.values().stream().anyMatch(stage -> stage.failedWith(AnalysisErrorKind.PERMANENT));
		boolean finished;
		if (failures.isEmpty()) {
			job.succeed(now);
			finished = true;
		}
		else if (permanent) {
			job.failPermanently(now, String.join("; ", failures));
			finished = true;
		}
		else {
			// 재시도가 남았으면 이 시도의 결과는 성공한 단계도 저장하지 않는다(P-09).
			finished = job.failTransiently(now, String.join("; ", failures));
		}
		Answer answer = job.getAnswer();
		if (finished && answer.isAnalyzedBy(job)) {
			answer.analyzed(failures.isEmpty(), resultOf(report, stages, videoKey), now);
			this.notifications.analysisFinished(answer, job, failures.isEmpty(), now);
		}
	}

	/**
	 * 썸네일과 재생용 영상은 성공이라고 보고해도 S3에 파일이 있을 때만 성공으로 본다. 없으면 일시적 실패다. 트랜잭션 밖에서
	 * 확인한다.
	 */
	private Map<AnalysisStage, StageReport> withUploadedFilesChecked(String videoKey,
			Map<AnalysisStage, StageReport> reported) {
		Map<AnalysisStage, StageReport> checked = new EnumMap<>(reported);
		checkUploaded(checked, AnalysisStage.THUMBNAIL, VideoFiles.nextTo(videoKey, VideoFiles.THUMBNAIL));
		checkUploaded(checked, AnalysisStage.TRANSCODE, VideoFiles.nextTo(videoKey, VideoFiles.PLAYBACK));
		return checked;
	}

	private void checkUploaded(Map<AnalysisStage, StageReport> stages, AnalysisStage stage, String key) {
		if (stages.get(stage).succeeded() && (key == null || this.storage.find(key).isEmpty())) {
			stages.put(stage, new StageReport(StageStatus.FAILED, AnalysisErrorKind.TRANSIENT,
					"성공이라고 보고했지만 올린 파일이 없다"));
		}
	}

	private static List<String> failuresOf(Map<AnalysisStage, StageReport> stages) {
		return stages.entrySet()
			.stream()
			.filter(entry -> entry.getValue().status() == StageStatus.FAILED)
			.map(entry -> entry.getKey() + ": " + entry.getValue().describe())
			.collect(Collectors.toList());
	}

	private static Answer.AnalysisResult resultOf(AnalysisReport report, Map<AnalysisStage, StageReport> stages,
			String videoKey) {
		boolean summarized = stages.get(AnalysisStage.SUMMARIZE).succeeded();
		String summary = (summarized && report.summary() != null && !report.summary().isBlank())
				? report.summary().strip() : null;
		return new Answer.AnalysisResult(
				stages.get(AnalysisStage.TRANSCRIBE).succeeded() ? report.transcript() : null,
				summarized ? report.title().strip() : null, summary,
				stages.get(AnalysisStage.THUMBNAIL).succeeded() ? VideoFiles.nextTo(videoKey, VideoFiles.THUMBNAIL)
						: null,
				stages.get(AnalysisStage.TRANSCODE).succeeded() ? VideoFiles.nextTo(videoKey, VideoFiles.PLAYBACK)
						: null);
	}

	/** 단계가 모두 있는지, 성공한 단계에 결과가 있는지, 길이가 맞는지 본다. */
	private static void validate(AnalysisReport report) {
		List<ApiProblem.FieldError> errors = new ArrayList<>();
		Map<AnalysisStage, StageReport> stages = report.stages();
		if (stages == null) {
			throw ApiException.validationFailed(List.of(new ApiProblem.FieldError("stages", "모든 단계의 상태를 보내야 합니다.")));
		}
		for (AnalysisStage stage : AnalysisStage.values()) {
			if (stages.get(stage) == null || stages.get(stage).status() == null) {
				errors.add(new ApiProblem.FieldError("stages." + stage, "모든 단계의 상태를 보내야 합니다."));
			}
		}
		if (!errors.isEmpty()) {
			throw ApiException.validationFailed(errors);
		}
		boolean anyFailed = stages.values().stream().anyMatch(stage -> stage.status() == StageStatus.FAILED);
		stages.forEach((stage, result) -> {
			if (result.status() == StageStatus.SKIPPED && stage != AnalysisStage.TRANSCODE && !anyFailed) {
				errors.add(new ApiProblem.FieldError("stages." + stage, "실패한 단계가 없으면 TRANSCODE만 건너뛸 수 있습니다."));
			}
		});
		if (stages.get(AnalysisStage.TRANSCRIBE).succeeded()
				&& (report.transcript() == null || report.transcript().isBlank())) {
			errors.add(new ApiProblem.FieldError("transcript", "TRANSCRIBE가 성공했으면 transcript를 보내야 합니다."));
		}
		if (stages.get(AnalysisStage.SUMMARIZE).succeeded()) {
			if (report.title() == null || report.title().isBlank() || report.title().strip().length() > TITLE_MAX_LENGTH) {
				errors.add(new ApiProblem.FieldError("title", "SUMMARIZE가 성공했으면 1자 이상 " + TITLE_MAX_LENGTH
						+ "자 이하의 제목을 보내야 합니다."));
			}
			if (report.summary() != null && report.summary().strip().length() > SUMMARY_MAX_LENGTH) {
				errors.add(new ApiProblem.FieldError("summary", "요약은 " + SUMMARY_MAX_LENGTH + "자 이하여야 합니다."));
			}
		}
		if (report.promptVersion() != null && report.promptVersion().length() > PROMPT_VERSION_MAX_LENGTH) {
			errors.add(new ApiProblem.FieldError("promptVersion", "프롬프트 버전은 " + PROMPT_VERSION_MAX_LENGTH
					+ "자 이하여야 합니다."));
		}
		if (!errors.isEmpty()) {
			throw ApiException.validationFailed(errors);
		}
	}

	/**
	 * 워커가 보고하는 한 시도의 결과. 성공한 단계의 결과만 채운다.
	 * @param attempt 작업을 가져갈 때 받은 시도 번호
	 * @param stages 다섯 단계 모두의 상태. TRANSCODE는 실행하지 않았으면 SKIPPED다
	 * @param modelVersions 결과를 만든 모델의 이름과 버전(예: {@code {"stt": "...", "summary": "..."}})
	 */
	public record AnalysisReport(int attempt, Map<AnalysisStage, StageReport> stages, String transcript, String title,
			String summary, Map<String, String> modelVersions, String promptVersion) {
	}

	/**
	 * 단계 하나의 결과.
	 * @param errorKind 실패했을 때의 종류. 없으면 일시적 실패로 본다(ADR 0004의 1번)
	 * @param error 실패 내용
	 */
	public record StageReport(StageStatus status, AnalysisErrorKind errorKind, String error) {

		boolean succeeded() {
			return this.status == StageStatus.SUCCEEDED;
		}

		boolean failedWith(AnalysisErrorKind kind) {
			return this.status == StageStatus.FAILED
					&& ((this.errorKind != null) ? this.errorKind : AnalysisErrorKind.TRANSIENT) == kind;
		}

		String describe() {
			return ((this.errorKind != null) ? this.errorKind : AnalysisErrorKind.TRANSIENT) + " "
					+ ((this.error != null) ? this.error : "");
		}

	}

	public enum StageStatus {

		SUCCEEDED, FAILED, SKIPPED

	}

}
