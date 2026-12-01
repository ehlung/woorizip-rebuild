package com.woorizip.question.domain;

import java.time.Instant;

import com.woorizip.family.domain.Family;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** 가족에 배정된 주차 질문. 답변은 이것에 붙는다(03-architecture 3장). */
@Entity
@Table(name = "family_questions")
public class FamilyQuestion {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_id", nullable = false, updatable = false)
	private Family family;

	@Column(name = "week_number", nullable = false, updatable = false)
	private int weekNumber;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "question_id", nullable = false, updatable = false)
	private Question question;

	@Column(name = "assigned_at", nullable = false, updatable = false)
	private Instant assignedAt;

	protected FamilyQuestion() {
	}

	public FamilyQuestion(Family family, int weekNumber, Question question, Instant assignedAt) {
		this.family = family;
		this.weekNumber = weekNumber;
		this.question = question;
		this.assignedAt = assignedAt;
	}

	public Long getId() {
		return this.id;
	}

	public int getWeekNumber() {
		return this.weekNumber;
	}

	public Question getQuestion() {
		return this.question;
	}

	public Instant getAssignedAt() {
		return this.assignedAt;
	}

}
