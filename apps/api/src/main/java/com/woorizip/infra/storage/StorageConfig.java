package com.woorizip.infra.storage;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {

	/**
	 * 서버가 S3에 접근할 자격 증명. 운영은 서버의 IAM 역할, 로컬은 {@code aws login} 프로필에서 읽는다(ADR 0014, ADR 0016).
	 * 처음 쓸 때 읽으므로 자격 증명이 없어도 서버는 켜진다.
	 */
	@Bean
	AwsCredentialsProvider awsCredentialsProvider() {
		return DefaultCredentialsProvider.builder().build();
	}

	@Bean
	S3Client s3Client(StorageProperties properties, AwsCredentialsProvider credentials) {
		S3ClientBuilder builder = S3Client.builder()
			.region(Region.of(properties.region()))
			.credentialsProvider(credentials);
		if (properties.endpoint() != null) {
			// 테스트용 S3 호환 서버는 경로 방식 주소를 쓴다.
			builder.endpointOverride(properties.endpoint()).forcePathStyle(true);
		}
		return builder.build();
	}

	/** 영상과 썸네일을 읽을 서명된 주소를 만든다. 서명만 하므로 네트워크를 쓰지 않는다. */
	@Bean(destroyMethod = "close")
	S3Presigner s3Presigner(StorageProperties properties, AwsCredentialsProvider credentials) {
		S3Presigner.Builder builder = S3Presigner.builder()
			.region(Region.of(properties.region()))
			.credentialsProvider(credentials);
		if (properties.endpoint() != null) {
			builder.endpointOverride(properties.endpoint())
				.serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
		}
		return builder.build();
	}

}
