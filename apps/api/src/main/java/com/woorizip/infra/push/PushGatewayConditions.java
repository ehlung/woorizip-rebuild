package com.woorizip.infra.push;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 어느 발송을 쓸지. local과 test 프로필은 가짜 발송이 기본이고, 다른 프로필(운영)은 늘 Expo로 보낸다. 가짜 발송은
 * 운영 설정으로 켤 수 없다(ADR 0005의 4번, ADR 0016).
 */
final class PushGatewayConditions {

	static final String EXPO_ENABLED = "woorizip.push.expo-enabled";

	private PushGatewayConditions() {
	}

	static boolean useExpo(Environment environment) {
		boolean development = environment.acceptsProfiles(Profiles.of("local", "test"));
		return !development || environment.getProperty(EXPO_ENABLED, Boolean.class, false);
	}

	static final class UseExpo implements Condition {

		@Override
		public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
			return useExpo(context.getEnvironment());
		}

	}

	static final class UseFake implements Condition {

		@Override
		public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
			return !useExpo(context.getEnvironment());
		}

	}

}
