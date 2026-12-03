package com.woorizip.answer.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.woorizip.family.domain.Family;
import com.woorizip.family.domain.Member;
import com.woorizip.question.domain.FamilyQuestion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * 영상 업로드 한 건 (ADR 0003, docs/plans/answers.md "PR 1: 업로드").
 *
 * <p>앱은 {@link #getUploadKey()}에 올린다. 업로드 주소는 {@link #UPLOAD_URL_TTL} 뒤 만료되고, 완료 알림은 발급 후
 * {@link #COMPLETION_WINDOW}까지 받는다. 완료를 확인하면 서버가 파일을 {@link #videoKey()}로 복사해 답변에 붙인다.
 * {@code uploads/}는 S3 수명 주기 규칙이 1일 뒤 지운다.
 */
@Entity
@Table(name = "upload_sessions")
public class UploadSession {

	/** 영상 형식은 H.264 mp4다(ADR 0003). */
	public static final String CONTENT_TYPE = "video/mp4";

	/** 3분 영상의 크기 목표가 100MB 미만이다(ADR 0003). 실제 크기는 앱 촬영 화면 PR에서 잰다(A-12). */
	public static final long MAX_BYTES = 100L * 1024 * 1024;

	/** 업로드 주소의 유효시간(ADR 0003). 만료된 주소로 올리면 S3가 막는다(A-09). */
	public static final Duration UPLOAD_URL_TTL = Duration.ofMinutes(15);

	/** 완료 알림을 받는 기간. uploads/ 수명 주기 규칙(1일)과 맞춘다(docs/plans/answers.md 2026-12-03). */
	public static final Duration COMPLETION_WINDOW = Duration.ofDays(1);

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_id", nullable = false, updatable = false)
	private Family family;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, updatable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_question_id", nullable = false, updatable = false)
	private FamilyQuestion familyQuestion;

	@Column(nullable = false, updatable = false)
	private boolean retake;

	@Column(name = "upload_key", nullable = false, updatable = false, length = 200)
	private String uploadKey;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "upload_expires_at", nullable = false, updatable = false)
	private Instant uploadExpiresAt;

	@Column(name = "completed_at")
	private Instant completedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "answer_id")
	private Answer answer;

	protected UploadSession() {
	}

	private UploadSession(Member member, FamilyQuestion familyQuestion, boolean retake, Instant now) {
		this.id = UUID.randomUUID();
		this.family = member.getFamily();
		this.member = member;
		this.familyQuestion = familyQuestion;
		this.retake = retake;
		this.uploadKey = "uploads/" + this.family.getId() + "/" + this.id + ".mp4";
		this.createdAt = now;
		this.uploadExpiresAt = now.plus(UPLOAD_URL_TTL);
	}

	/**
	 * @param retake 발급할 때 그 질문에 이 구성원의 답변이 있는지. 다시 찍기 횟수를 셀 때 쓴다
	 */
	public static UploadSession issue(Member member, FamilyQuestion familyQuestion, boolean retake, Instant now) {
		return new UploadSession(member, familyQuestion, retake, now);
	}

	/** 완료된 영상을 둘 키. 수명 주기 규칙이 지우지 않는 경로이고, 영상 하나마다 폴더가 따로 있다({@link VideoFiles}). */
	public String videoKey() {
		return VideoFiles.original(this.family.getId(), this.id);
	}

	public boolean belongsTo(long memberId, long familyId) {
		return this.member.getId() == memberId && this.family.getId() == familyId;
	}

	public boolean isCompleted() {
		return this.completedAt != null;
	}

	/** 발급 후 {@link #COMPLETION_WINDOW} 안이면 완료를 받는다. */
	public boolean acceptsCompletionAt(Instant now) {
		return now.isBefore(this.createdAt.plus(COMPLETION_WINDOW));
	}

	public void complete(Answer answer, Instant now) {
		this.answer = answer;
		this.completedAt = now;
	}

	public UUID getId() {
		return this.id;
	}

	public FamilyQuestion getFamilyQuestion() {
		return this.familyQuestion;
	}

	public boolean isRetake() {
		return this.retake;
	}

	public String getUploadKey() {
		return this.uploadKey;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUploadExpiresAt() {
		return this.uploadExpiresAt;
	}

	public Answer getAnswer() {
		return this.answer;
	}

}
