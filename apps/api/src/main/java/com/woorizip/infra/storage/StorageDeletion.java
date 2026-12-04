package com.woorizip.infra.storage;

import java.time.Duration;
import java.time.Instant;
import java.util.regex.Pattern;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * S3 경로 하나를 지우는 작업 (03-architecture 9장, docs/plans/answers.md "PR 2-2"). 지우기는 여러 번 해도 결과가 같다.
 */
@Entity
@Table(name = "storage_deletions")
public class StorageDeletion {

	/**
	 * 지울 수 있는 경로 모양. 영상 하나의 폴더, V9 전에 만든 로컬 답변의 영상 키 하나, 회원 탈퇴 때 지우는 업로드 파일
	 * 키 하나다. 빈 경로나 다른 모양으로 버킷 전체를 지우지 않도록 DB 제약(V14)과 같은 모양만 받는다.
	 */
	static final Pattern ALLOWED_PREFIX = Pattern.compile("^families/[0-9]+/videos/[0-9a-f-]{36}/$"
			+ "|^videos/[0-9]+/[0-9a-f-]{36}\\.mp4$|^uploads/[0-9]+/[0-9a-f-]{36}\\.mp4$");

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, updatable = false, length = 300)
	private String prefix;

	@Column(name = "run_after", nullable = false)
	private Instant runAfter;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "last_error", length = 1000)
	private String lastError;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected StorageDeletion() {
	}

	StorageDeletion(String prefix, Instant runAfter, Instant now) {
		if (!ALLOWED_PREFIX.matcher(prefix).matches()) {
			throw new IllegalArgumentException("지울 수 없는 경로다: " + prefix);
		}
		this.prefix = prefix;
		this.runAfter = runAfter;
		this.createdAt = now;
	}

	/** 스케줄러가 잡았다. 지우는 도중 서버가 멈추면 {@code retryAt}에 다시 잡힌다. */
	void claim(Instant retryAt) {
		this.runAfter = retryAt;
	}

	/** 실패하면 1분, 5분, 15분 뒤에, 그 뒤로는 1시간마다 다시 한다. 지워야 하는 영상이라 포기하지 않는다. */
	void failed(Instant now, String error) {
		this.attempts++;
		this.runAfter = now.plus(backoff(this.attempts));
		this.lastError = (error != null && error.length() > 1000) ? error.substring(0, 1000) : error;
	}

	static Duration backoff(int attempts) {
		return switch (attempts) {
			case 1 -> Duration.ofMinutes(1);
			case 2 -> Duration.ofMinutes(5);
			case 3 -> Duration.ofMinutes(15);
			default -> Duration.ofHours(1);
		};
	}

	public Long getId() {
		return this.id;
	}

	public String getPrefix() {
		return this.prefix;
	}

	public Instant getRunAfter() {
		return this.runAfter;
	}

	public int getAttempts() {
		return this.attempts;
	}

}
