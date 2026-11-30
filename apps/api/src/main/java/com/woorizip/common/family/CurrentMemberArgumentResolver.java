package com.woorizip.common.family;

import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** 컨트롤러 인자 {@link CurrentMember}에 {@link FamilyAccessInterceptor}가 확인한 구성원을 넣는다. */
class CurrentMemberArgumentResolver implements HandlerMethodArgumentResolver {

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return parameter.getParameterType() == CurrentMember.class;
	}

	@Override
	public CurrentMember resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
			NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
		Object member = webRequest.getAttribute(FamilyAccessInterceptor.CURRENT_MEMBER, RequestAttributes.SCOPE_REQUEST);
		if (member == null) {
			// 가족 경로가 아닌 API가 CurrentMember를 받으려 한 경우다. 권한 확인 없이 구성원을 쓰지 않게 막는다.
			throw new IllegalStateException("CurrentMember는 /families/{familyId}/... 경로의 API에서만 받을 수 있다");
		}
		return (CurrentMember) member;
	}

}
