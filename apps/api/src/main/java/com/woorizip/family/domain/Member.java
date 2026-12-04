package com.woorizip.family.domain;

import java.time.Instant;

import com.woorizip.user.domain.User;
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
 * 사용자의 가족 소속. 가족 안의 활동(답변, 반응)은 사용자가 아니라 구성원을 가리킨다 (ADR 0008).
 * 별명은 가족마다 다를 수 있도록 구성원에 둔다. 같은 가족의 활성 구성원끼리는 별명이 겹치지 않는다(V13).
 */
@Entity
@Table(name = "members")
public class Member {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "family_id", nullable = false)
	private Family family;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private MemberRole role;

	@Column(nullable = false, length = 20)
	private String nickname;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 10)
	private MemberStatus status;

	@Column(name = "joined_at", nullable = false, updatable = false)
	private Instant joinedAt;

	@Column(name = "left_at")
	private Instant leftAt;

	protected Member() {
	}

	private Member(Family family, User user, MemberRole role, String nickname, Instant joinedAt) {
		this.family = family;
		this.user = user;
		this.role = role;
		this.nickname = nickname;
		this.status = MemberStatus.ACTIVE;
		this.joinedAt = joinedAt;
	}

	/** 가족을 만든 사람. 가입 때의 별명을 그대로 쓴다. 가족의 첫 구성원이라 겹치지 않는다. */
	public static Member owner(Family family, User user, Instant joinedAt) {
		return new Member(family, user, MemberRole.OWNER, user.getNickname(), joinedAt);
	}

	/** 초대 코드로 들어온 사람. 가족에 같은 별명이 있으면 다른 별명으로 들어온다. */
	public static Member member(Family family, User user, String nickname, Instant joinedAt) {
		return new Member(family, user, MemberRole.MEMBER, nickname, joinedAt);
	}

	/**
	 * 사용자의 가족 소속을 바꾸는 요청(가족 만들기, 초대 코드로 참여, 회원 탈퇴)이 하나씩 처리되도록 잡는 잠금의 이름.
	 */
	public static String membershipLockName(long userId) {
		return "family-membership:" + userId;
	}

	public void leave(Instant leftAt) {
		this.status = MemberStatus.LEFT;
		this.leftAt = leftAt;
	}

	public Long getId() {
		return id;
	}

	public Family getFamily() {
		return family;
	}

	public User getUser() {
		return user;
	}

	public MemberRole getRole() {
		return role;
	}

	public String getNickname() {
		return nickname;
	}

	public MemberStatus getStatus() {
		return status;
	}

	public Instant getJoinedAt() {
		return joinedAt;
	}

	public Instant getLeftAt() {
		return leftAt;
	}

}
