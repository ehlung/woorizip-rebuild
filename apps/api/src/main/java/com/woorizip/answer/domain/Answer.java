package com.woorizip.answer.domain;

import java.time.Instant;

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

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "current_job_id")
	private AnalysisJob currentJob;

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
	 * 다시 찍은 영상으로 바꾼다. 이전 영상의 작업을 취소하고, 이전 영상에서 AI가 만든 제목, 요약, 썸네일을 비운 뒤 분석
	 * 중으로 돌아간다(docs/plans/answers.md 2026-12-03).
	 * @return 바뀌기 전 영상의 키. 커밋 뒤 저장소에서 지운다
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
		this.updatedAt = now;
		return previous;
	}

	/** 지금 영상을 분석할 작업을 붙인다. 작업은 저장된 뒤에 붙인다(답변과 작업이 서로를 가리킨다). */
	public void analyzeWith(AnalysisJob job) {
		if (job.getAnswer() != this || !job.getVideoKey().equals(this.videoKey)) {
			throw new IllegalArgumentException("이 답변의 지금 영상에 대한 작업이 아니다");
		}
		this.currentJob = job;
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

	public AnalysisJob getCurrentJob() {
		return this.currentJob;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getUpdatedAt() {
		return this.updatedAt;
	}

}
