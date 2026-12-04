package com.woorizip.analysis.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.woorizip.analysis.domain.AnalysisJob;
import com.woorizip.analysis.domain.AnalysisJobRepository;
import com.woorizip.analysis.domain.AnalysisJobRepository.JobOwner;
import com.woorizip.analysis.domain.AnalysisJobStatus;
import com.woorizip.answer.domain.Answer;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.notification.application.PushNotifications;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * lease가 지나도록 결과가 오지 않은 작업을 일시적 실패로 처리한다 (ADR 0004, 03-architecture 5장 "작업 상태").
 *
 * <p>재시도가 남았으면 간격을 두고 다시 기다리게 하고, 다 썼으면 실패로 끝내고 답변을 분석 실패로 바꾼다. 답변을 바꿀 수
 * 있어서 답변 삭제, 다시 찍기 완료와 같은 잠금을 먼저 잡고 그다음 작업 행을 잠근다(docs/plans/answers.md "PR 4-1").
 */
@Service
public class LeaseExpiry {

	/** 한 번에 처리하는 작업 수. 남은 작업은 다음 실행에서 처리한다. */
	static final int MAX_PER_RUN = 50;

	private final AnalysisJobRepository jobs;

	private final AdvisoryLocks locks;

	private final PushNotifications notifications;

	private final TransactionTemplate transaction;

	private final Clock clock;

	LeaseExpiry(AnalysisJobRepository jobs, AdvisoryLocks locks, PushNotifications notifications,
			TransactionTemplate transaction, Clock clock) {
		this.jobs = jobs;
		this.locks = locks;
		this.notifications = notifications;
		this.transaction = transaction;
		this.clock = clock;
	}

	/** lease가 지난 작업을 처리하고 처리한 수를 돌려준다. */
	public int expireDue() {
		List<Long> expired = this.transaction.execute(status -> this.jobs
			.findLeaseExpired(AnalysisJobStatus.RUNNING, this.clock.instant(), Limit.of(MAX_PER_RUN)));
		int handled = 0;
		for (long jobId : expired) {
			if (Boolean.TRUE.equals(this.transaction.execute(status -> expire(jobId)))) {
				handled++;
			}
		}
		return handled;
	}

	private boolean expire(long jobId) {
		JobOwner owner = this.jobs.findOwner(jobId).orElse(null);
		if (owner == null) {
			return false;
		}
		this.locks.lockForTransaction(Answer.lockName(owner.getMemberId(), owner.getFamilyQuestionId()));
		// 잠금을 기다리는 동안 결과가 왔거나, 다시 찍기로 취소됐거나, 다른 서버가 먼저 처리했을 수 있어 다시 본다.
		AnalysisJob job = this.jobs.lockById(jobId).orElse(null);
		Instant now = this.clock.instant();
		if (job == null || !job.isLeaseExpiredAt(now)) {
			return false;
		}
		if (job.leaseExpired(now)) {
			Answer answer = job.getAnswer();
			if (answer.isAnalyzedBy(job)) {
				answer.analysisFailed(now);
				this.notifications.analysisFinished(answer, job, false, now);
			}
		}
		return true;
	}

}
