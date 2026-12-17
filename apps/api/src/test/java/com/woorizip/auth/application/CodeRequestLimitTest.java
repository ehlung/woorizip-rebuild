package com.woorizip.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

/** 두 제한이 겹칠 때와 경계만 본다. 응답의 {@code Retry-After}는 SignupTest와 PasswordResetTest가 확인한다. */
class CodeRequestLimitTest {

	private static final Instant NOW = Instant.parse("2026-12-17T14:00:00Z");

	@Test
	void 요청한_적이_없거나_1분이_지났으면_통과한다() {
		assertThatCode(() -> CodeRequestLimit.check(List.of(), NOW)).doesNotThrowAnyException();
		assertThatCode(() -> CodeRequestLimit.check(List.of(NOW.minusSeconds(60)), NOW)).doesNotThrowAnyException();
	}

	@Test
	void 두_제한에_함께_걸리면_더_늦게_풀리는_쪽을_알린다() {
		// 하루 제한은 10초 뒤에 풀리지만, 마지막 요청이 10초 전이라 1분 제한은 50초 뒤에 풀린다.
		assertWait(tenRequests(Duration.ofSeconds(10), Duration.ofDays(1).minusSeconds(10)), Duration.ofSeconds(50));
		// 마지막 요청이 10초 전이어도, 하루 제한이 3시간 뒤에 풀리면 3시간이다.
		assertWait(tenRequests(Duration.ofSeconds(10), Duration.ofHours(21)), Duration.ofHours(3));
	}

	/** 최근 것부터 10번. 첫 값은 마지막 요청, 끝 값은 가장 이른 요청이 얼마 전이었는지다. */
	private static List<Instant> tenRequests(Duration latestAgo, Duration earliestAgo) {
		List<Instant> times = new ArrayList<>();
		times.add(NOW.minus(latestAgo));
		for (int i = 1; i < 9; i++) {
			times.add(NOW.minus(latestAgo).minus(Duration.ofMinutes(i)));
		}
		times.add(NOW.minus(earliestAgo));
		return times;
	}

	private static void assertWait(List<Instant> latestFirst, Duration expected) {
		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> CodeRequestLimit.check(latestFirst, NOW))
			.satisfies(ex -> assertThat(ex.code()).isEqualTo(ErrorCode.TOO_MANY_REQUESTS))
			.extracting("retryAfter")
			.isEqualTo(expected);
	}

}
