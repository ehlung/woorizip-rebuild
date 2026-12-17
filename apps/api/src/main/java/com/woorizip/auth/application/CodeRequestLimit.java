package com.woorizip.auth.application;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;

/**
 * 인증 코드 요청 횟수 제한. 이메일마다 1분에 한 번, 하루에 10번까지 요청할 수 있다. 가입과 비밀번호 재설정이 같은 규칙을 쓴다
 * (docs/plans/auth.md).
 *
 * <p>지난 요청 시각만으로 판단하므로, 가입 여부와 관계없이 요청을 기록하면 제한과 남은 시간도 가입 여부와 관계없이 같다(A-85).
 */
final class CodeRequestLimit {

	/** 이 기간 안에 만든 요청만 센다. */
	static final Duration WINDOW = Duration.ofDays(1);

	static final int MAX_IN_WINDOW = 10;

	static final Duration INTERVAL = Duration.ofMinutes(1);

	private CodeRequestLimit() {
	}

	/**
	 * 지금 요청할 수 없으면 429를 던지고, 다시 요청할 수 있을 때까지 남은 시간을 {@code Retry-After}로 알린다. 두 제한에 함께
	 * 걸리면 더 늦게 풀리는 쪽을 알린다.
	 * @param latestFirst {@link #WINDOW} 안에 만든 요청 시각. 최근 것부터
	 */
	static void check(List<Instant> latestFirst, Instant now) {
		Instant availableAt = availableAt(latestFirst);
		if (availableAt.isAfter(now)) {
			throw ApiException.retryAfter(ErrorCode.TOO_MANY_REQUESTS, Duration.between(now, availableAt));
		}
	}

	private static Instant availableAt(List<Instant> latestFirst) {
		if (latestFirst.isEmpty()) {
			return Instant.MIN;
		}
		Instant afterInterval = latestFirst.getFirst().plus(INTERVAL);
		if (latestFirst.size() < MAX_IN_WINDOW) {
			return afterInterval;
		}
		// 최근 10번 가운데 가장 이른 요청이 하루를 넘기면 하루 안의 요청이 9번이 되어 다시 요청할 수 있다.
		Instant afterWindow = latestFirst.get(MAX_IN_WINDOW - 1).plus(WINDOW);
		return afterWindow.isAfter(afterInterval) ? afterWindow : afterInterval;
	}

}
