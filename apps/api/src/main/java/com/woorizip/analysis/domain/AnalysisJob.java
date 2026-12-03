package com.woorizip.analysis.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import com.woorizip.answer.domain.Answer;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 답변의 영상 하나에 대한 분석 작업 (ADR 0002, 03-architecture 5장). 다시 찍으면 새 작업이 생기고 이전 작업은 취소된다.
 *
 * <p>워커가 가져갈 때마다 시도 번호를 올리고 lease를 준다(docs/plans/answers.md "PR 4-1"). 워커는 그 시도 번호로 결과를
 * 보고하고, 지금 시도 번호와 같을 때만 받는다("PR 4-2", ADR 0004의 3번).
 */
@Entity
@Table(name = "analysis_jobs")
public class AnalysisJob {

	/** 워커가 작업을 가져간 뒤 결과를 보고해야 하는 시간. 15분에서 시작하고 실측 후 조정한다(03-architecture 5장). */
	public static final Duration LEASE = Duration.ofMinutes(15);

	/** 첫 시도와 재시도 3회(ADR 0004의 1번). */
	public static final int MAX_ATTEMPTS = 4;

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

	@Enumerated(EnumType.STRING)
	@Column(name = "last_error_kind", length = 20)
	private AnalysisErrorKind lastErrorKind;

	@Column(name = "last_error", length = 1000)
	private String lastError;

	/** 결과를 만든 모델의 이름과 버전. AI 품질 평가(ADR 0013)에 쓴다. */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "model_versions")
	private Map<String, String> modelVersions;

	@Column(name = "prompt_version", length = 50)
	private String promptVersion;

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
	public void cancelIfActive(Instant now) {
		if (this.status.isActive()) {
			this.status = AnalysisJobStatus.CANCELLED;
			this.leaseUntil = null;
			this.updatedAt = now;
		}
	}

	/** 워커에 넘긴다. 시도 번호를 올리고, 지금부터 {@link #LEASE} 안에 결과가 와야 한다. */
	public void start(Instant now) {
		if (this.status != AnalysisJobStatus.PENDING) {
			throw new IllegalStateException("기다리는 작업만 넘길 수 있다: " + this.status);
		}
		this.status = AnalysisJobStatus.RUNNING;
		this.attempt++;
		this.leaseUntil = now.plus(LEASE);
		this.updatedAt = now;
	}

	public boolean isLeaseExpiredAt(Instant now) {
		return this.status == AnalysisJobStatus.RUNNING && !this.leaseUntil.isAfter(now);
	}

	/**
	 * lease가 지나도록 결과가 오지 않았다. 일시적 실패와 같게 처리하고 시도 한 번으로 센다(ADR 0004의 1번).
	 * @return 재시도를 모두 써서 실패로 끝났는지
	 */
	public boolean leaseExpired(Instant now) {
		return failTransiently(now, "lease가 끝나도록 결과가 오지 않았다");
	}

	/** 보고한 시도 번호의 결과를 받을지. 처리 중이고 지금 시도 번호와 같아야 한다(ADR 0004의 3번). */
	public boolean accepts(int reportedAttempt) {
		return this.status == AnalysisJobStatus.RUNNING && this.attempt == reportedAttempt;
	}

	/** 모든 단계가 성공했다. */
	public void succeed(Instant now) {
		this.status = AnalysisJobStatus.SUCCEEDED;
		this.leaseUntil = null;
		this.updatedAt = now;
	}

	/** 영구 실패다. 다시 시도하지 않는다(ADR 0004의 1번). */
	public void failPermanently(Instant now, String error) {
		this.lastErrorKind = AnalysisErrorKind.PERMANENT;
		this.lastError = truncate(error);
		this.status = AnalysisJobStatus.FAILED;
		this.leaseUntil = null;
		this.updatedAt = now;
	}

	/**
	 * 일시적으로 실패했다. 재시도가 남았으면 {@link #retryDelay(int)} 뒤에 다시 넘기고, 다 썼으면 실패로 끝낸다.
	 * @return 실패로 끝났는지
	 */
	public boolean failTransiently(Instant now, String error) {
		this.lastErrorKind = AnalysisErrorKind.TRANSIENT;
		this.lastError = truncate(error);
		this.leaseUntil = null;
		this.updatedAt = now;
		if (this.attempt >= MAX_ATTEMPTS) {
			this.status = AnalysisJobStatus.FAILED;
			return true;
		}
		this.status = AnalysisJobStatus.PENDING;
		this.runAfter = now.plus(retryDelay(this.attempt));
		return false;
	}

	/** 이 시도의 결과를 만든 모델과 프롬프트 버전을 남긴다. */
	public void recordVersions(Map<String, String> modelVersions, String promptVersion) {
		this.modelVersions = modelVersions;
		this.promptVersion = promptVersion;
	}

	private static String truncate(String error) {
		return (error.length() > 1000) ? error.substring(0, 1000) : error;
	}

	/** {@code attempt}번째 시도가 실패한 뒤 기다리는 시간. 1분, 5분, 15분이다(ADR 0004의 1번). */
	static Duration retryDelay(int attempt) {
		return switch (attempt) {
			case 1 -> Duration.ofMinutes(1);
			case 2 -> Duration.ofMinutes(5);
			case 3 -> Duration.ofMinutes(15);
			default -> throw new IllegalArgumentException("재시도는 세 번까지다: " + attempt);
		};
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

	public Instant getLeaseUntil() {
		return this.leaseUntil;
	}

	public AnalysisErrorKind getLastErrorKind() {
		return this.lastErrorKind;
	}

}
