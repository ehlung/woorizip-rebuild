package com.woorizip.family.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 가족 공간. 구성원은 초대 코드로 들어온다. */
@Entity
@Table(name = "families")
public class Family {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 20)
	private String name;

	@Column(name = "invite_code", nullable = false, unique = true, length = 8)
	private String inviteCode;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	/** 다음 질문을 배정할 시각. 비어 있으면 더 배정할 질문이 없다(docs/plans/questions.md). */
	@Column(name = "next_question_at")
	private Instant nextQuestionAt;

	protected Family() {
	}

	public Family(String name, String inviteCode, Instant createdAt) {
		this.name = name;
		this.inviteCode = inviteCode;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getInviteCode() {
		return inviteCode;
	}

	public void scheduleNextQuestion(Instant at) {
		this.nextQuestionAt = at;
	}

	/** 질문 은행을 다 써서 더 배정하지 않는다. */
	public void stopQuestions() {
		this.nextQuestionAt = null;
	}

	public Instant getNextQuestionAt() {
		return this.nextQuestionAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
