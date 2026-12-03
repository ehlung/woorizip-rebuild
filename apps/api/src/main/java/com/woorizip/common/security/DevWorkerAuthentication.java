package com.woorizip.common.security;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

/**
 * 로컬 개발과 테스트에서만 쓰는 워커 인증. {@value #HEADER} 헤더가 {@code true}이면 워커로 본다.
 *
 * <p>local과 test 프로필에서만 등록되어 운영 설정으로는 켤 수 없다(ADR 0005의 4번). 가짜 메일 발송과 같은 방식이다.
 * ADR 0005의 인증 방식을 확정하면 운영용 인증을 따로 둔다.
 */
@Component
@Profile({ "local", "test" })
class DevWorkerAuthentication {

	static final String HEADER = "X-Dev-Worker";

	/** 개발용 워커 요청이면 워커 권한을, 아니면 null을 준다. */
	Authentication authenticate(HttpServletRequest request) {
		if (!"true".equals(request.getHeader(HEADER))) {
			return null;
		}
		return UsernamePasswordAuthenticationToken.authenticated("dev-worker", null,
				List.of(new SimpleGrantedAuthority(InternalApiSecurityConfig.WORKER)));
	}

}
