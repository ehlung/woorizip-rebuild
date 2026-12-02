package com.woorizip;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;

/**
 * S3 기본 동작(올리기, 확인, 복사, 지우기)을 S3Mock 컨테이너로 확인한다 (ADR 0016의 C).
 *
 * <p>S3Mock은 서명과 업로드 조건을 검사하지 않는다(S3Mock README "Presigned URLs: Accepted but not validated"). 조건과
 * 만료는 개발용 버킷 테스트(S3PostPolicyRealBucketTest, A-08, A-09)가 확인한다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class S3MockConfiguration {

	static final String IMAGE = "adobe/s3mock:5.2.3";

	static final int PORT = 9090;

	@Bean
	GenericContainer<?> s3MockContainer() {
		return new GenericContainer<>(IMAGE).withExposedPorts(PORT)
			.withEnv("COM_ADOBE_TESTING_S3MOCK_STORE_INITIAL_BUCKETS", "woorizip-test")
			.waitingFor(Wait.forHttp("/favicon.ico").forPort(PORT));
	}

	@Bean
	DynamicPropertyRegistrar s3MockEndpoint(GenericContainer<?> s3MockContainer) {
		return registry -> registry.add("woorizip.storage.endpoint",
				() -> "http://" + s3MockContainer.getHost() + ":" + s3MockContainer.getMappedPort(PORT));
	}

	/** S3Mock은 자격 증명을 검사하지 않는다. 테스트가 실제 AWS 자격 증명을 찾지 않게 고정 값을 쓴다. */
	@Bean
	@Primary
	AwsCredentialsProvider testAwsCredentials() {
		return StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test"));
	}

}
