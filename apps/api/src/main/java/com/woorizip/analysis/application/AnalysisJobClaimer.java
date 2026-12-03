package com.woorizip.analysis.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import com.woorizip.analysis.domain.AnalysisJob;
import com.woorizip.analysis.domain.AnalysisJobRepository;
import com.woorizip.answer.domain.VideoFiles;
import com.woorizip.infra.storage.VideoStorage;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 워커에 분석 작업을 넘긴다 (ADR 0002, 03-architecture 5장, docs/plans/answers.md "PR 4-1").
 *
 * <p>가져갈 작업이 없으면 {@link AnalysisProperties#claimWait()}까지 기다리며 다시 본다(long polling). 기다리는 동안 DB
 * 연결과 트랜잭션은 잡지 않는다. 워커에 줄 주소는 트랜잭션 밖에서 만든다.
 */
@Service
@EnableConfigurationProperties(AnalysisProperties.class)
public class AnalysisJobClaimer {

	private final AnalysisJobRepository jobs;

	private final VideoStorage storage;

	private final TransactionTemplate transaction;

	private final AnalysisProperties properties;

	private final Clock clock;

	AnalysisJobClaimer(AnalysisJobRepository jobs, VideoStorage storage, TransactionTemplate transaction,
			AnalysisProperties properties, Clock clock) {
		this.jobs = jobs;
		this.storage = storage;
		this.transaction = transaction;
		this.properties = properties;
		this.clock = clock;
	}

	/** 다음 작업을 넘긴다. 기다려도 없으면 빈 값이다. */
	public Optional<ClaimedJob> claim() {
		long deadline = System.nanoTime() + this.properties.claimWait().toNanos();
		while (true) {
			Optional<ClaimedJob> claimed = claimOnce();
			if (claimed.isPresent() || System.nanoTime() >= deadline) {
				return claimed;
			}
			try {
				Thread.sleep(this.properties.claimPollInterval());
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				return Optional.empty();
			}
		}
	}

	private Optional<ClaimedJob> claimOnce() {
		Instant now = this.clock.instant();
		Started started = this.transaction.execute(status -> this.jobs.lockNextPending(now).map(job -> {
			job.start(now);
			return Started.of(job);
		}).orElse(null));
		return Optional.ofNullable(started).map(this::withUrls);
	}

	private ClaimedJob withUrls(Started job) {
		String thumbnailKey = VideoFiles.nextTo(job.videoKey(), VideoFiles.THUMBNAIL);
		String playbackKey = VideoFiles.nextTo(job.videoKey(), VideoFiles.PLAYBACK);
		return new ClaimedJob(job.jobId(), job.attempt(), job.leaseUntil(), job.questionText(),
				this.storage.presignRead(job.videoKey(), AnalysisJob.LEASE),
				(thumbnailKey != null) ? this.storage.presignWrite(thumbnailKey, "image/jpeg", AnalysisJob.LEASE) : null,
				(playbackKey != null) ? this.storage.presignWrite(playbackKey, "video/mp4", AnalysisJob.LEASE) : null);
	}

	/**
	 * 워커에 넘긴 작업. 주소는 lease와 같이 15분 뒤 만료된다. 워커는 저장소 키 없이 이 주소로만 읽고 쓴다(ADR 0003).
	 * @param attempt 시도 번호. 결과를 보고할 때 그대로 보낸다(ADR 0004의 3번)
	 * @param leaseUntil 이 시각까지 결과를 보고해야 한다
	 * @param videoUrl 원본 영상 읽기 주소
	 * @param thumbnailUploadUrl 썸네일 쓰기 주소(PUT, {@code image/jpeg})
	 * @param playbackUploadUrl 재생용 영상 쓰기 주소(PUT, {@code video/mp4})
	 */
	public record ClaimedJob(long jobId, int attempt, Instant leaseUntil, String questionText, String videoUrl,
			String thumbnailUploadUrl, String playbackUploadUrl) {
	}

	private record Started(long jobId, int attempt, Instant leaseUntil, String videoKey, String questionText) {

		static Started of(AnalysisJob job) {
			return new Started(job.getId(), job.getAttempt(), job.getLeaseUntil(), job.getVideoKey(),
					job.getAnswer().getFamilyQuestion().getQuestion().getText());
		}

	}

}
