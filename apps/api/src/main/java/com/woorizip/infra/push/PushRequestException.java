package com.woorizip.infra.push;

/**
 * 요청 전체가 실패했다. 429, 5xx, 연결 실패는 다시 보내면 나아질 수 있고, 400 같은 다른 오류는 다시 보내도 같다
 * (Expo 문서 "Retry on failure").
 */
public class PushRequestException extends RuntimeException {

	private final boolean retryable;

	public PushRequestException(String message, boolean retryable, Throwable cause) {
		super(message, cause);
		this.retryable = retryable;
	}

	public boolean isRetryable() {
		return this.retryable;
	}

}
