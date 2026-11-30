package com.woorizip.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * 로그인한 사용자. 컨트롤러 메서드의 인자로 받으면 access token의 사용자 ID(subject)가 들어온다.
 *
 * <p>가족 경로({@code /families/{familyId}/...})의 API는 이것 대신 {@code CurrentMember}를 받는다. 가족 리소스의 권한은
 * 사용자가 아니라 구성원으로 판단한다(ADR 0008).
 */
public record CurrentUser(long id) {

	/** access token으로 인증된 요청에서만 부른다. 로그인 없이 여는 주소에서 부르면 프로그램 오류다. */
	public static CurrentUser current() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (!(authentication instanceof JwtAuthenticationToken token)) {
			throw new IllegalStateException("access token으로 인증된 요청이 아니다");
		}
		return new CurrentUser(Long.parseLong(token.getToken().getSubject()));
	}

}
