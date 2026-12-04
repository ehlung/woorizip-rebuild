package com.woorizip.notification.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 기기 하나에 보낼 알림 하나 (03-architecture 7장의 PushDelivery, docs/plans/push.md "PR 1"). 원인과 같은
 * 트랜잭션에서 저장하고 스케줄러가 보낸다.
 */
@Entity
@Table(name = "push_deliveries")
public class PushDelivery {

	/** 첫 시도와 재시도 3회. */
	public static final int MAX_ATTEMPTS = 4;

	/** Expo는 보낸 지 15분 뒤 영수증(push receipt)을 확인하라고 권한다(Expo 문서 "Check push receipts for errors"). */
	public static final Duration RECEIPT_DELAY = Duration.ofMinutes(15);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "device_id", nullable = false, updatable = false)
	private PushDevice device;

	@Column(name = "cause_key", nullable = false, updatable = false, length = 120)
	private String causeKey;

	@Column(nullable = false, updatable = false, length = 200)
	private String title;

	@Column(nullable = false, updatable = false, length = 500)
	private String body;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, updatable = false)
	private Map<String, String> data;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PushDeliveryStatus status;

	@Column(name = "send_after", nullable = false)
	private Instant sendAfter;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "last_error", length = 1000)
	private String lastError;

	@Column(name = "ticket_id", length = 100)
	private String ticketId;

	@Column(name = "receipt_check_after")
	private Instant receiptCheckAfter;

	@Column(name = "receipt_checked_at")
	private Instant receiptCheckedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "finished_at")
	private Instant finishedAt;

	protected PushDelivery() {
	}

	/** 스케줄러가 잡았다. 보내는 도중 서버가 멈추면 {@code retryAt}에 다시 잡힌다. */
	public void claim(Instant retryAt) {
		this.sendAfter = retryAt;
	}

	/** Expo가 받았다. 15분 뒤 영수증을 확인한다. */
	public void sent(String ticketId, Instant now) {
		this.status = PushDeliveryStatus.SENT;
		this.ticketId = ticketId;
		this.receiptCheckAfter = now.plus(RECEIPT_DELAY);
		this.finishedAt = now;
	}

	/** 다시 보내도 같아서 끝낸다. */
	public void failed(Instant now, String error) {
		this.attempts++;
		this.status = PushDeliveryStatus.FAILED;
		this.lastError = truncate(error);
		this.finishedAt = now;
	}

	/** 다시 보내면 나아질 수 있다. 1분, 5분, 15분 뒤 다시 보내고, 네 번째도 실패하면 끝낸다. */
	public void retryLater(Instant now, String error) {
		this.attempts++;
		this.lastError = truncate(error);
		if (this.attempts >= MAX_ATTEMPTS) {
			this.status = PushDeliveryStatus.FAILED;
			this.finishedAt = now;
			return;
		}
		this.sendAfter = now.plus(retryDelay(this.attempts));
	}

	public void receiptChecked(Instant now) {
		this.receiptCheckedAt = now;
	}

	static Duration retryDelay(int attempts) {
		return switch (attempts) {
			case 1 -> Duration.ofMinutes(1);
			case 2 -> Duration.ofMinutes(5);
			case 3 -> Duration.ofMinutes(15);
			default -> throw new IllegalArgumentException("재시도는 세 번까지다: " + attempts);
		};
	}

	private static String truncate(String error) {
		return (error != null && error.length() > 1000) ? error.substring(0, 1000) : error;
	}

	public Long getId() {
		return this.id;
	}

	public PushDevice getDevice() {
		return this.device;
	}

	public String getTitle() {
		return this.title;
	}

	public String getBody() {
		return this.body;
	}

	public Map<String, String> getData() {
		return this.data;
	}

	public String getTicketId() {
		return this.ticketId;
	}

	public Instant getFinishedAt() {
		return this.finishedAt;
	}

}
