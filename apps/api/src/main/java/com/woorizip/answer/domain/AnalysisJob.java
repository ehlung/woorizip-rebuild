package com.woorizip.answer.domain;

import java.time.Duration;
import java.time.Instant;

import com.woorizip.family.domain.Family;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * 답변의 영상 하나에 대한 분석 작업 (ADR 0002, 03-architecture 5장). 다시 찍으면 새 작업이 생기고 이전 작업은 취소된다.
 *
 * <p>워커가 작업을 가져가고 결과를 보고하는 부분(시도 번호, lease, 재시도)은 docs/plans/answers.md PR 4에서 만든다.
 */
@Entity
@Table(name = "analysis_jobs")
public class AnalysisJob {

	/** 워커가 작업을 가져간 뒤 결과를 보고해야 하는 시간. 15분에서 시작하고 실측 후 조정한다(03-architecture 5장). */
	public static final Duration LEASE = Duration.ofMinutes(15);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "answer_id", nullable = false, updatable = false)
	private Answer answer;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_id", nullable = false, updatable = false)
	private Family family;

	@Column(name = "video_key", nullable = false, updatable = false, length = 200)
	private String videoKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AnalysisJobStatus status;

	@Column(nullable = false)
	private int attempt;

	@Column(name = "lease_until")
	private Instant leaseUntil;

	@Column(name = "run_after", nullable = false)
	private Instant runAfter;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected AnalysisJob() {
	}

	private AnalysisJob(Answer answer, String videoKey, Instant now) {
		this.answer = answer;
		this.family = answer.getFamily();
		this.videoKey = videoKey;
		this.status = AnalysisJobStatus.PENDING;
		this.attempt = 0;
		this.runAfter = now;
		this.createdAt = now;
		this.updatedAt = now;
	}

	/** 답변의 지금 영상을 분석할 작업. 워커가 바로 가져갈 수 있다. */
	public static AnalysisJob pendingFor(Answer answer, Instant now) {
		return new AnalysisJob(answer, answer.getVideoKey(), now);
	}

	/** 기다리거나 처리 중이면 취소한다. 처리 중인 워커의 결과는 시도 번호 확인으로 버려진다(ADR 0004의 3번). */
	void cancelIfActive(Instant now) {
		if (this.status.isActive()) {
			this.status = AnalysisJobStatus.CANCELLED;
			this.leaseUntil = null;
			this.updatedAt = now;
		}
	}

	public Long getId() {
		return this.id;
	}

	public Answer getAnswer() {
		return this.answer;
	}

	public String getVideoKey() {
		return this.videoKey;
	}

	public AnalysisJobStatus getStatus() {
		return this.status;
	}

	public int getAttempt() {
		return this.attempt;
	}

	public Instant getRunAfter() {
		return this.runAfter;
	}

}
