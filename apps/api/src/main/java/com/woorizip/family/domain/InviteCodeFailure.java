package com.woorizip.family.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 사용자가 틀린 초대 코드를 넣은 기록 하나 (docs/plans/family.md PR 2). */
@Entity
@Table(name = "invite_code_failures")
public class InviteCodeFailure {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false, updatable = false)
	private long userId;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected InviteCodeFailure() {
	}

	public InviteCodeFailure(long userId, Instant createdAt) {
		this.userId = userId;
		this.createdAt = createdAt;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
