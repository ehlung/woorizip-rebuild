package com.woorizip.notification.domain;

import java.time.Instant;

import com.woorizip.family.domain.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** 알림을 받을 기기 하나 (03-architecture 3장의 PushDevice). 한 기기(토큰)는 한 구성원에게만 등록된다. */
@Entity
@Table(name = "push_devices")
public class PushDevice {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@Column(nullable = false, updatable = false, length = 255)
	private String token;

	@Column(name = "registered_at", nullable = false)
	private Instant registeredAt;

	protected PushDevice() {
	}

	public Long getId() {
		return this.id;
	}

	public Member getMember() {
		return this.member;
	}

	public String getToken() {
		return this.token;
	}

}
