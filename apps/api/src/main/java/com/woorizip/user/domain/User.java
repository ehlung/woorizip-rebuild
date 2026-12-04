package com.woorizip.user.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 서비스 계정. 가족 리소스의 권한은 {@code Member}로 판단한다 (ADR 0008). 별명은 가입 때 받고, 가족에 들어갈 때 그
 * 가족에서 쓸 별명의 처음 값이 된다(docs/plans/family.md 2026-12-04).
 */
@Entity
@Table(name = "users")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 20)
	private String nickname;

	@Enumerated(EnumType.STRING)
	@Column(name = "screen_size", nullable = false, length = 10)
	private ScreenSize screenSize;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected User() {
	}

	public User(String nickname, ScreenSize screenSize, Instant createdAt) {
		this.nickname = nickname;
		this.screenSize = screenSize;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public String getNickname() {
		return nickname;
	}

	public ScreenSize getScreenSize() {
		return screenSize;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
