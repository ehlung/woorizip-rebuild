package com.woorizip.answer.domain;

import java.time.Instant;

import com.woorizip.analysis.domain.AnalysisJob;
import com.woorizip.family.domain.Family;
import com.woorizip.family.domain.Member;
import com.woorizip.question.domain.FamilyQuestion;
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
 * 구성원이 질문에 남긴 영상 답변 (03-architecture 3장). 업로드가 끝나 서버가 파일을 확인한 뒤에야 생기므로 "업로드 중"
 * 상태가 없다. 한 사람은 한 질문에 답변 하나이고, 다시 찍으면 영상을 바꾼다(ADR 0004의 5번).
 */
@Entity
@Table(name = "answers")
public class Answer {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_id", nullable = false, updatable = false)
	private Family family;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_question_id", nullable = false, updatable = false)
	private FamilyQuestion familyQuestion;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, updatable = false)
	private Member member;

	@Column(name = "video_key", nullable = false, length = 200)
	private String videoKey;

	@Enumerated(EnumType.STRING)
	@Column(name = "analysis_status", nullable = false, length = 20)
	private AnalysisStatus analysisStatus;

	@Column(length = 100)
	private String title;

	@Column(length = 2000)
	private String summary;

	@Column(name = "thumbnail_key", length = 200)
	private String thumbnailKey;

	/** 워커가 형식을 바꿔 올린 재생용 영상. 있으면 원본 대신 재생한다(03-architecture 6장). */
	@Column(name = "playback_key", length = 200)
	private String playbackKey;

	@Column(columnDefinition = "TEXT")
	private String transcript;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "current_job_id")
	private AnalysisJob currentJob;

	/** 작성자가 제목을 직접 고친 시각. 있으면 분석 결과로 덮어쓰지 않는다(03-architecture 5장). */
	@Column(name = "title_edited_at")
	private Instant titleEditedAt;

	@Column(name = "summary_edited_at")
	private Instant summaryEditedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Answer() {
	}

	private Answer(FamilyQuestion familyQuestion, Member member, String videoKey, Instant now) {
		this.family = member.getFamily();
		this.familyQuestion = familyQuestion;
		this.member = member;
		this.videoKey = videoKey;
		this.analysisStatus = AnalysisStatus.ANALYZING;
		this.createdAt = now;
		this.updatedAt = now;
	}

	/** 업로드를 확인한 첫 답변. 분석 중으로 시작한다. */
	public static Answer analyzing(FamilyQuestion familyQuestion, Member member, String videoKey, Instant now) {
		return new Answer(familyQuestion, member, videoKey, now);
	}

	/**
	 * 다시 찍은 영상으로 바꾼다. 이전 영상의 작업을 취소하고, 제목, 요약, 썸네일을 비운 뒤 분석 중으로 돌아간다. 작성자가
	 * 직접 고친 제목과 요약도 비운다(docs/plans/answers.md 2026-12-03, 사용자 결정).
	 * @return 바뀌기 전 영상의 키. 같은 트랜잭션에서 삭제 작업으로 넘긴다
	 */
	public String replaceVideo(String newVideoKey, Instant now) {
		String previous = this.videoKey;
		if (this.currentJob != null) {
			this.currentJob.cancelIfActive(now);
		}
		this.videoKey = newVideoKey;
		this.analysisStatus = AnalysisStatus.ANALYZING;
		this.title = null;
		this.summary = null;
		this.thumbnailKey = null;
		this.playbackKey = null;
		this.transcript = null;
		this.titleEditedAt = null;
		this.summaryEditedAt = null;
		this.updatedAt = now;
		return previous;
	}

	/** 작성자가 제목을 고친다. 이후 분석 결과로 덮어쓰지 않는다. */
	public void editTitle(String title, Instant now) {
		this.title = title;
		this.titleEditedAt = now;
		this.updatedAt = now;
	}

	/** 작성자가 요약을 고친다. 빈 글자로 고치면 요약을 비운 채로 둔다. */
	public void editSummary(String summary, Instant now) {
		this.summary = summary;
		this.summaryEditedAt = now;
		this.updatedAt = now;
	}

	public boolean isWrittenBy(long memberId) {
		return this.member.getId() == memberId;
	}

	/** 지우기 전에 지금 작업을 떼어 낸다. 답변과 작업이 서로를 가리키므로 작업 행을 먼저 지울 수 있게 한다. */
	public void detachCurrentJob() {
		this.currentJob = null;
	}

	/**
	 * 같은 구성원의 같은 질문에 대한 업로드 세션 발급, 완료, 답변 삭제를 하나씩 처리하는 advisory lock 이름. 한 사람은 한
	 * 질문에 답변 하나다.
	 */
	public static String lockName(long memberId, long familyQuestionId) {
		return "answer:" + memberId + ":" + familyQuestionId;
	}

	/** 지금 영상을 분석할 작업을 붙인다. 작업은 저장된 뒤에 붙인다(답변과 작업이 서로를 가리킨다). */
	public void analyzeWith(AnalysisJob job) {
		if (job.getAnswer() != this || !job.getVideoKey().equals(this.videoKey)) {
			throw new IllegalArgumentException("이 답변의 지금 영상에 대한 작업이 아니다");
		}
		this.currentJob = job;
	}

	/** 이 작업이 지금 영상을 분석하는 작업인지. 다시 찍기로 취소된 작업이면 false다. */
	public boolean isAnalyzedBy(AnalysisJob job) {
		return this.currentJob != null && this.currentJob.getId().equals(job.getId());
	}

	/**
	 * 분석이 끝났다. 성공한 단계의 결과만 넘겨받고, 넘겨받지 않은 것은 비워 둬 앱이 기본값을 보여 준다. 작성자가 직접 고친
	 * 제목과 요약은 덮어쓰지 않는다(03-architecture 5장).
	 * @param complete 모든 단계가 성공했는지. 아니면 분석 실패로 공개한다
	 */
	public void analyzed(boolean complete, AnalysisResult result, Instant now) {
		if (result.title() != null && this.titleEditedAt == null) {
			this.title = result.title();
		}
		if (result.summary() != null && this.summaryEditedAt == null) {
			this.summary = result.summary();
		}
		this.transcript = result.transcript();
		this.thumbnailKey = result.thumbnailKey();
		this.playbackKey = result.playbackKey();
		this.analysisStatus = complete ? AnalysisStatus.READY : AnalysisStatus.ANALYSIS_FAILED;
		this.updatedAt = now;
	}

	/** 분석 결과 가운데 답변에 붙일 것. 성공하지 않은 단계의 값은 null이다. */
	public record AnalysisResult(String transcript, String title, String summary, String thumbnailKey,
			String playbackKey) {
	}

	/** 재생할 영상의 키. 재생용 영상이 있으면 그것을 쓴다. */
	public String playableKey() {
		return (this.playbackKey != null) ? this.playbackKey : this.videoKey;
	}

	/**
	 * 분석이 끝내 실패했다. 영상은 그대로 재생하고, 비어 있는 제목, 요약, 썸네일은 앱이 기본값으로 보여 준다(ADR 0004의
	 * 2번).
	 */
	public void analysisFailed(Instant now) {
		this.analysisStatus = AnalysisStatus.ANALYSIS_FAILED;
		this.updatedAt = now;
	}

	public Long getId() {
		return this.id;
	}

	public Family getFamily() {
		return this.family;
	}

	public FamilyQuestion getFamilyQuestion() {
		return this.familyQuestion;
	}

	public Member getMember() {
		return this.member;
	}

	public String getVideoKey() {
		return this.videoKey;
	}

	public AnalysisStatus getAnalysisStatus() {
		return this.analysisStatus;
	}

	public String getTitle() {
		return this.title;
	}

	public String getSummary() {
		return this.summary;
	}

	public String getThumbnailKey() {
		return this.thumbnailKey;
	}

	public String getPlaybackKey() {
		return this.playbackKey;
	}

	public String getTranscript() {
		return this.transcript;
	}

	public AnalysisJob getCurrentJob() {
		return this.currentJob;
	}

	public Instant getTitleEditedAt() {
		return this.titleEditedAt;
	}

	public Instant getSummaryEditedAt() {
		return this.summaryEditedAt;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

}
