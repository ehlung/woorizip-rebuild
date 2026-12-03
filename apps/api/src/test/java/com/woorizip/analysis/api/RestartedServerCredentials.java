package com.woorizip.analysis.api;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;

/**
 * {@link AnalysisJobClaimTest}가 새로 띄우는 서버에 넣는 설정. 실제 AWS 자격 증명을 찾지 않게 한다. 주소 서명은 네트워크
 * 없이 한다. 테스트 클래스 안에 두면 그 테스트의 컨텍스트에도 들어가므로 따로 둔다.
 */
@TestConfiguration(proxyBeanMethods = false)
class RestartedServerCredentials {

	@Bean
	@Primary
	AwsCredentialsProvider restartedServerAwsCredentials() {
		return StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"));
	}

}
