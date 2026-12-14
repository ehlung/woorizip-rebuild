package com.woorizip.auth.api;

import java.time.Instant;

import com.woorizip.auth.application.IssuedEmailCode;

/**
 * 메일 코드 요청(가입, 비밀번호 재설정)의 응답. 가입 여부와 관계없이 같은 값이다. 앱은 남은 초를 응답을 받은 순간부터 센다.
 */
record EmailCodeResponse(Instant expiresAt, long expiresInSeconds) {

	static EmailCodeResponse from(IssuedEmailCode code) {
		return new EmailCodeResponse(code.expiresAt(), code.expiresIn().toSeconds());
	}

}
