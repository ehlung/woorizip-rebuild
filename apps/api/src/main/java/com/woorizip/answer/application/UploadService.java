package com.woorizip.answer.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.woorizip.analysis.domain.AnalysisJob;
import com.woorizip.analysis.domain.AnalysisJobRepository;
import com.woorizip.answer.domain.AnalysisStatus;
import com.woorizip.answer.domain.Answer;
import com.woorizip.answer.domain.AnswerRepository;
import com.woorizip.answer.domain.UploadSession;
import com.woorizip.answer.domain.UploadSessionRepository;
import com.woorizip.answer.domain.VideoFiles;
import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.common.family.CurrentMember;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.infra.storage.S3PostPolicySigner.PresignedPost;
import com.woorizip.infra.storage.StorageDeleter;
import com.woorizip.infra.storage.VideoStorage;
import com.woorizip.notification.application.PushNotifications;
import com.woorizip.question.domain.FamilyQuestion;
import com.woorizip.question.domain.FamilyQuestionRepository;
import com.woorizip.question.domain.QuestionSchedule;
import com.woorizip.reaction.domain.ReactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 영상 답변 업로드 (ADR 0003, ADR 0004, docs/plans/answers.md "PR 1: 업로드").
 *
 * <ol>
 * <li>세션 발급: 이번 주 질문인지, 다시 찍기 횟수가 남았는지 확인하고 업로드 폼을 준다.</li>
 * <li>완료 확인: S3에 파일이 있는지 보고 영상 경로로 복사한 뒤, 한 트랜잭션에서 답변과 분석 작업을 저장한다. 다시 찍어
 * 바뀐 이전 영상은 같은 트랜잭션에서 삭제 작업으로 넘긴다.</li>
 * </ol>
 *
 * <p>S3 요청(서명할 자격 증명 읽기, 파일 확인, 복사)은 트랜잭션 밖에서 해 DB 연결을 오래 잡지 않는다. 같은 구성원의 같은
 * 질문에 대한 발급과 완료는 advisory lock으로 하나씩 처리한다.
 */
@Service
public class UploadService {

	/** 답변 하나당 하루 다시 찍기 횟수(ADR 0004의 5번). 하루는 한국 시간 0시부터다. */
	static final int DAILY_RETAKE_LIMIT = 20;

	private final UploadSessionRepository sessions;

	private final AnswerRepository answers;

	private final AnalysisJobRepository jobs;

	private final FamilyQuestionRepository familyQuestions;

	private final MemberRepository members;

	private final VideoStorage storage;

	private final StorageDeleter deleter;

	private final ReactionRepository reactions;

	private final PushNotifications notifications;

	private final AdvisoryLocks locks;

	private final TransactionTemplate transaction;

	private final Clock clock;

	UploadService(UploadSessionRepository sessions, AnswerRepository answers, AnalysisJobRepository jobs,
			FamilyQuestionRepository familyQuestions, MemberRepository members, VideoStorage storage,
			StorageDeleter deleter, ReactionRepository reactions, PushNotifications notifications, AdvisoryLocks locks,
			TransactionTemplate transaction, Clock clock) {
		this.sessions = sessions;
		this.answers = answers;
		this.jobs = jobs;
		this.familyQuestions = familyQuestions;
		this.members = members;
		this.storage = storage;
		this.deleter = deleter;
		this.reactions = reactions;
		this.notifications = notifications;
		this.locks = locks;
		this.transaction = transaction;
		this.clock = clock;
	}

	/**
	 * 이번 주 질문에 올릴 업로드 세션을 발급한다. 그 질문에 내 답변이 있으면 다시 찍기다.
	 * @param weekNumber 앱이 보고 있던 주차. 그사이 새 질문이 배정됐으면 거부한다
	 */
	public IssuedSession issue(CurrentMember member, int weekNumber) {
		Instant now = this.clock.instant();
		UploadSession session = this.transaction.execute(status -> {
			FamilyQuestion current = this.familyQuestions.findFirstByFamilyIdOrderByWeekNumberDesc(member.familyId())
				.orElseThrow(() -> new ApiException(ErrorCode.QUESTION_NOT_CURRENT));
			if (current.getWeekNumber() != weekNumber) {
				throw new ApiException(ErrorCode.QUESTION_NOT_CURRENT);
			}
			this.locks.lockForTransaction(Answer.lockName(member.memberId(), current.getId()));
			boolean retake = this.answers.existsByMemberIdAndFamilyQuestionId(member.memberId(), current.getId());
			if (retake) {
				checkRetakeLimit(member.memberId(), current.getId(), now);
			}
			Member writer = this.members.getReferenceById(member.memberId());
			return this.sessions.save(UploadSession.issue(writer, current, retake, now));
		});
		PresignedPost post = this.storage.presignUpload(session.getUploadKey(), UploadSession.CONTENT_TYPE,
				UploadSession.MAX_BYTES, UploadSession.UPLOAD_URL_TTL, now);
		List<FormField> fields = post.fields()
			.entrySet()
			.stream()
			.map(field -> new FormField(field.getKey(), field.getValue()))
			.toList();
		return new IssuedSession(session.getId(), session.isRetake(),
				new UploadForm(post.url(), fields, post.expiresAt()));
	}

	/**
	 * 업로드를 확인하고 답변을 저장한다. 이미 완료된 세션이면 그 답변을 그대로 돌려준다(A-10). 다시 찍기면 영상을 바꾸고
	 * 이전 영상의 작업을 취소한 뒤 새 작업을 만든다(A-20).
	 */
	public CompletedUpload complete(CurrentMember member, UUID sessionId) {
		Instant now = this.clock.instant();
		SessionView view = this.transaction.execute(status -> SessionView.of(findOwn(member, sessionId)));
		if (view.answer() != null) {
			return view.answer();
		}
		if (!view.acceptsCompletion(now)) {
			throw new ApiException(ErrorCode.UPLOAD_SESSION_EXPIRED);
		}
		VideoStorage.StoredObject uploaded = this.storage.find(view.uploadKey())
			.orElseThrow(() -> new ApiException(ErrorCode.UPLOAD_NOT_COMPLETED));
		if (uploaded.size() < 1 || uploaded.size() > UploadSession.MAX_BYTES
				|| !UploadSession.CONTENT_TYPE.equals(uploaded.contentType())) {
			throw new ApiException(ErrorCode.UPLOAD_INVALID);
		}
		// 같은 세션의 완료 알림이 동시에 와도 같은 파일을 같은 키로 복사할 뿐이라 결과가 같다.
		this.storage.copy(view.uploadKey(), view.videoKey());

		return this.transaction.execute(status -> saveAnswer(member, sessionId, view.familyQuestionId(), now));
	}

	/**
	 * 잠금을 먼저 잡고 세션을 읽는다. 잠금 전에 읽어 두면 이 트랜잭션은 그 값을 다시 쓰므로, 잠금을 기다리는 동안 다른
	 * 완료 알림이 끝낸 결과를 보지 못하고 답변을 한 번 더 만든다.
	 */
	private CompletedUpload saveAnswer(CurrentMember member, UUID sessionId, long familyQuestionId, Instant now) {
		this.locks.lockForTransaction(Answer.lockName(member.memberId(), familyQuestionId));
		UploadSession locked = findOwn(member, sessionId);
		if (locked.isCompleted()) {
			return CompletedUpload.of(locked.getAnswer());
		}

		String videoKey = locked.videoKey();
		Answer answer = this.answers.findByMemberIdAndFamilyQuestionId(member.memberId(), familyQuestionId)
			.orElse(null);
		if (answer == null) {
			Member writer = this.members.getReferenceById(member.memberId());
			answer = this.answers.save(Answer.analyzing(locked.getFamilyQuestion(), writer, videoKey, now));
			this.notifications.answerPosted(answer, now);
		}
		else {
			// 워커에 넘기거나 lease를 만료시키는 쪽과 같은 작업 행을 바꾸므로, 행을 잠가 최신 상태에서 취소한다. 답변 잠금을
			// 먼저 잡고 작업 행을 잠그는 순서는 lease 만료와 같다(docs/plans/answers.md "PR 4-1").
			if (answer.getCurrentJob() != null) {
				this.jobs.lockById(answer.getCurrentJob().getId());
			}
			String replaced = answer.replaceVideo(videoKey, now);
			// 새 작업은 저장하는 즉시 INSERT된다(IDENTITY). 이전 작업의 취소를 먼저 반영해야 "답변 하나에 진행 중인
			// 작업은 하나" 제약(analysis_jobs_one_active_per_answer)에 걸리지 않는다.
			this.jobs.flush();
			// 취소된 작업을 처리하던 워커가 아직 이전 영상을 읽고 있을 수 있어, 작업 임대 시간이 지난 뒤 한 번 더 지운다.
			this.deleter.schedule(VideoFiles.prefixOf(replaced), now, VideoFiles.DELETE_AGAIN_AFTER);
			// 가족이 남긴 반응은 이전 영상에 대한 것이라 지운다. 앱은 다시 찍기 전에 이를 알린다(docs/plans/answers.md "PR 3").
			this.reactions.deleteByAnswerId(answer.getId());
			this.notifications.answerRetaken(answer, sessionId, now);
		}
		AnalysisJob job = this.jobs.save(AnalysisJob.pendingFor(answer, now));
		answer.analyzeWith(job);
		locked.complete(answer, now);
		return CompletedUpload.of(answer);
	}

	private UploadSession findOwn(CurrentMember member, UUID sessionId) {
		return this.sessions.findById(sessionId)
			.filter(session -> session.belongsTo(member.memberId(), member.familyId()))
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
	}

	/** 한국 시간 0시부터 센 다시 찍기 세션이 한도면 다음 0시까지 기다리게 한다. */
	private void checkRetakeLimit(long memberId, long familyQuestionId, Instant now) {
		LocalDate today = LocalDate.ofInstant(now, QuestionSchedule.ZONE);
		Instant startOfToday = today.atStartOfDay(QuestionSchedule.ZONE).toInstant();
		long retakes = this.sessions.countByMemberIdAndFamilyQuestionIdAndRetakeTrueAndCreatedAtGreaterThanEqual(
				memberId, familyQuestionId, startOfToday);
		if (retakes >= DAILY_RETAKE_LIMIT) {
			Instant tomorrow = today.plusDays(1).atStartOfDay(QuestionSchedule.ZONE).toInstant();
			throw ApiException.retryAfter(ErrorCode.RETAKE_LIMIT_EXCEEDED, Duration.between(now, tomorrow));
		}
	}

	/** 업로드 폼. 앱은 fields를 순서대로 넣고 파일을 마지막에 넣어 url로 보낸다. */
	public record UploadForm(String url, List<FormField> fields, Instant expiresAt) {
	}

	public record FormField(String name, String value) {
	}

	/** @param retake 그 질문에 내 답변이 있어 영상을 바꾸는 업로드인지 */
	public record IssuedSession(UUID sessionId, boolean retake, UploadForm upload) {
	}

	public record CompletedUpload(long answerId, int weekNumber, AnalysisStatus analysisStatus) {

		static CompletedUpload of(Answer answer) {
			return new CompletedUpload(answer.getId(), answer.getFamilyQuestion().getWeekNumber(),
					answer.getAnalysisStatus());
		}

	}

	/** 트랜잭션 밖에서 S3를 확인할 때 쓰는 세션 값. */
	private record SessionView(long familyQuestionId, String uploadKey, String videoKey, Instant createdAt,
			CompletedUpload answer) {

		static SessionView of(UploadSession session) {
			CompletedUpload answer = session.isCompleted() ? CompletedUpload.of(session.getAnswer()) : null;
			return new SessionView(session.getFamilyQuestion().getId(), session.getUploadKey(), session.videoKey(),
					session.getCreatedAt(), answer);
		}

		boolean acceptsCompletion(Instant now) {
			return now.isBefore(this.createdAt.plus(UploadSession.COMPLETION_WINDOW));
		}

	}

}
