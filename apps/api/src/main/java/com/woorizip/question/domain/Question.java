package com.woorizip.question.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 질문 은행의 질문 하나. {@code position} 순서대로 1주차부터 배정한다(docs/plans/questions.md). */
@Entity
@Table(name = "questions")
public class Question {

	@Id
	private Long id;

	@Column(nullable = false, unique = true)
	private int position;

	@Column(nullable = false, length = 200)
	private String text;

	protected Question() {
	}

	public Long getId() {
		return this.id;
	}

	public int getPosition() {
		return this.position;
	}

	public String getText() {
		return this.text;
	}

}
