package com.woorizip.common.family;

import java.util.List;

import com.woorizip.family.domain.MemberRepository;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** 가족 경로에 권한 확인을 걸고, 컨트롤러가 확인된 구성원을 인자로 받게 한다 (ADR 0008). */
@Configuration(proxyBeanMethods = false)
class FamilyWebConfig implements WebMvcConfigurer {

	static final String FAMILY_PATH = "/families/{familyId}/**";

	private final MemberRepository members;

	FamilyWebConfig(MemberRepository members) {
		this.members = members;
	}

	@Override
	public void addInterceptors(InterceptorRegistry registry) {
		registry.addInterceptor(new FamilyAccessInterceptor(this.members)).addPathPatterns(FAMILY_PATH);
	}

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(new CurrentMemberArgumentResolver());
	}

}
