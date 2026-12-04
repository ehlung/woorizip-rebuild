package com.woorizip.infra.push;

import java.net.URI;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 푸시 발송 설정 (docs/plans/push.md).
 *
 * @param expoEnabled local과 test 프로필에서도 실제 Expo로 보낼지. 실기기를 확인할 때만 켠다(ADR 0016). 다른
 * 프로필은 늘 Expo로 보낸다
 * @param expoBaseUrl Expo 푸시 서비스 주소. 테스트가 흉내 낸 서버로 바꾼다
 */
@ConfigurationProperties("woorizip.push")
public record PushProperties(@DefaultValue("false") boolean expoEnabled,
		@DefaultValue("https://exp.host") URI expoBaseUrl) {
}
