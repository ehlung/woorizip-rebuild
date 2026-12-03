package com.woorizip.common.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * AI 워커만 부르는 내부 API(`/internal/**`)의 보안 규칙 (ADR 0005, docs/plans/answers.md 2026-12-03).
 *
 * <p>공개 API와 규칙을 나눠 앱의 access token으로는 통과하지 못하고, 워커 권한({@link #WORKER})이 있어야 한다. ADR
 * 0005의 인증 방식이 확정되기 전까지 워커 권한은 local과 test 프로필에서만 등록되는 {@link DevWorkerAuthentication}으로만
 * 받는다. 그래서 다른 프로필(운영)에서는 내부 API가 닫혀 있다.
 */
@Configuration(proxyBeanMethods = false)
class InternalApiSecurityConfig {

	static final String WORKER = "ANALYSIS_WORKER";

	@Bean
	@Order(Ordered.HIGHEST_PRECEDENCE)
	SecurityFilterChain internalApiSecurity(HttpSecurity http, ProblemDetailSecurityHandler errors,
			ObjectProvider<DevWorkerAuthentication> devWorker) throws Exception {
		http.securityMatcher("/internal/**")
			.csrf(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(requests -> requests.anyRequest().hasAuthority(WORKER))
			.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(errors).accessDeniedHandler(errors));
		DevWorkerAuthentication dev = devWorker.getIfAvailable();
		if (dev != null) {
			http.addFilterBefore(new DevWorkerFilter(dev), AuthorizationFilter.class);
		}
		return http.build();
	}

	/** 개발용 워커 인증을 요청에 적용한다. 빈이 아니어서 서블릿 필터로 따로 등록되지 않는다. */
	private static final class DevWorkerFilter extends OncePerRequestFilter {

		private final DevWorkerAuthentication authentication;

		DevWorkerFilter(DevWorkerAuthentication authentication) {
			this.authentication = authentication;
		}

		@Override
		protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
				throws ServletException, IOException {
			Authentication worker = this.authentication.authenticate(request);
			if (worker != null) {
				SecurityContext context = SecurityContextHolder.createEmptyContext();
				context.setAuthentication(worker);
				SecurityContextHolder.setContext(context);
			}
			chain.doFilter(request, response);
		}

	}

}
