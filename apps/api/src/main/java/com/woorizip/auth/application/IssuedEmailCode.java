package com.woorizip.auth.application;

import java.time.Duration;
import java.time.Instant;

/**
 * 메일 코드 요청(가입, 비밀번호 재설정)으로 저장한 코드의 만료 시각과, 요청 시각부터 만료까지 남은 시간. 앱은 남은 시간을
 * 응답을 받은 순간부터 세어 기기 시계가 서버와 달라도 코드 입력 화면(user-flows 화면 A-14, A-12)의 남은 시간이 어긋나지
 * 않게 한다(plans/auth.md 정한 것 2026-12-12).
 */
public record IssuedEmailCode(Instant expiresAt, Duration expiresIn) {

	static IssuedEmailCode of(Instant requestedAt, Instant expiresAt) {
		return new IssuedEmailCode(expiresAt, Duration.between(requestedAt, expiresAt));
	}

}
