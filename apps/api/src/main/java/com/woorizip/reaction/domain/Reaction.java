package com.woorizip.reaction.domain;

import java.time.Instant;

import com.woorizip.answer.domain.Answer;
import com.woorizip.family.domain.Member;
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

/** 구성원이 답변에 남긴 반응 하나 (03-architecture 3장). 답변, 구성원, 종류마다 하나다. */
@Entity
@Table(name = "reactions")
public class Reaction {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "answer_id", nullable = false, updatable = false)
	private Answer answer;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false, updatable = false)
	private Member member;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 20)
	private ReactionType type;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected Reaction() {
	}

	public Reaction(Answer answer, Member member, ReactionType type, Instant now) {
		this.answer = answer;
		this.member = member;
		this.type = type;
		this.createdAt = now;
	}

	public Long getId() {
		return this.id;
	}

	public Member getMember() {
		return this.member;
	}

	public ReactionType getType() {
		return this.type;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
