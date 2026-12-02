package com.woorizip.infra.storage;

import java.net.URI;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 영상 저장소(S3) 설정 (ADR 0003, ADR 0016). 값이 없으면 서버가 시작하지 않는다.
 *
 * <p>자격 증명은 설정에 두지 않고 AWS SDK의 기본 순서(환경 변수, {@code AWS_PROFILE}, 서버의 IAM 역할)로 읽는다.
 *
 * @param bucket 영상 버킷. 비공개로 두고 읽기와 쓰기 모두 서명된 주소로만 한다
 * @param region 버킷의 리전
 * @param endpoint 테스트용 S3 호환 서버(S3Mock) 주소. 비어 있으면 AWS S3를 쓴다
 */
@Validated
@ConfigurationProperties("woorizip.storage")
public record StorageProperties(@NotBlank String bucket, @NotBlank String region, URI endpoint) {
}
