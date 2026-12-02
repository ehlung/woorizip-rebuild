package com.woorizip.infra.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import com.woorizip.infra.storage.S3PostPolicySigner.Credentials;
import com.woorizip.infra.storage.S3PostPolicySigner.PresignedPost;
import com.woorizip.infra.storage.S3PostPolicySigner.Upload;
import org.junit.jupiter.api.Test;

/**
 * POST 방식 업로드 서명을 AWS 공식 Python SDK(botocore 1.44.17)와 비교한다.
 *
 * <p>기준값은 botocore의 {@code generate_presigned_post}에 아래와 같은 입력(시각 2026-12-02T09:30:00Z 고정, AWS
 * 문서의 예시 키)을 넣어 만들었다. 정책과 서명값이 글자까지 같으면 서명 계산이 AWS SDK와 같다는 뜻이다. S3가 조건을
 * 실제로 막는지는 {@code S3PostPolicyRealBucketTest}가 개발용 버킷에서 확인한다.
 */
class S3PostPolicySignerTest {

	private static final Instant NOW = Instant.parse("2026-12-02T09:30:00.123456Z");

	private static final Upload UPLOAD = new Upload("woorizip-dev-videos", "ap-northeast-2",
			"uploads/families/1/sessions/abc.mp4", "video/mp4", 104_857_600, Duration.ofMinutes(15), null);

	private static final String ACCESS_KEY = "AKIAIOSFODNN7EXAMPLE";

	private static final String SECRET_KEY = "wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY";

	@Test
	void 세션_토큰이_있으면_botocore와_정책과_서명이_같다() {
		PresignedPost post = S3PostPolicySigner.presign(UPLOAD,
				new Credentials(ACCESS_KEY, SECRET_KEY, "EXAMPLE/SESSION+TOKEN="), NOW);

		assertThat(post.fields().get("policy")).isEqualTo(
				"eyJleHBpcmF0aW9uIjogIjIwMjYtMTItMDJUMDk6NDU6MDBaIiwgImNvbmRpdGlvbnMiOiBbWyJjb250ZW50LWxlbmd0aC1yYW5nZSIsIDEsIDEwNDg1NzYwMF0sIHsiQ29udGVudC1UeXBlIjogInZpZGVvL21wNCJ9LCB7ImJ1Y2tldCI6ICJ3b29yaXppcC1kZXYtdmlkZW9zIn0sIHsia2V5IjogInVwbG9hZHMvZmFtaWxpZXMvMS9zZXNzaW9ucy9hYmMubXA0In0sIHsieC1hbXotYWxnb3JpdGhtIjogIkFXUzQtSE1BQy1TSEEyNTYifSwgeyJ4LWFtei1jcmVkZW50aWFsIjogIkFLSUFJT1NGT0ROTjdFWEFNUExFLzIwMjYxMjAyL2FwLW5vcnRoZWFzdC0yL3MzL2F3czRfcmVxdWVzdCJ9LCB7IngtYW16LWRhdGUiOiAiMjAyNjEyMDJUMDkzMDAwWiJ9LCB7IngtYW16LXNlY3VyaXR5LXRva2VuIjogIkVYQU1QTEUvU0VTU0lPTitUT0tFTj0ifV19");
		assertThat(post.fields().get("x-amz-signature"))
			.isEqualTo("32438ea889174177a8ceba750ddee7f1ac329057ef5fe8cb9848b3ac6dbe75d7");
		assertThat(post.fields()).containsEntry("x-amz-credential",
				"AKIAIOSFODNN7EXAMPLE/20261202/ap-northeast-2/s3/aws4_request")
			.containsEntry("x-amz-date", "20261202T093000Z")
			.containsEntry("x-amz-security-token", "EXAMPLE/SESSION+TOKEN=")
			.containsEntry("key", "uploads/families/1/sessions/abc.mp4")
			.containsEntry("Content-Type", "video/mp4");
		assertThat(post.expiresAt()).isEqualTo(Instant.parse("2026-12-02T09:45:00Z"));
	}

	@Test
	void 세션_토큰이_없으면_토큰_조건이_빠지고_botocore와_같다() {
		PresignedPost post = S3PostPolicySigner.presign(UPLOAD, new Credentials(ACCESS_KEY, SECRET_KEY, null), NOW);

		assertThat(post.fields().get("policy")).isEqualTo(
				"eyJleHBpcmF0aW9uIjogIjIwMjYtMTItMDJUMDk6NDU6MDBaIiwgImNvbmRpdGlvbnMiOiBbWyJjb250ZW50LWxlbmd0aC1yYW5nZSIsIDEsIDEwNDg1NzYwMF0sIHsiQ29udGVudC1UeXBlIjogInZpZGVvL21wNCJ9LCB7ImJ1Y2tldCI6ICJ3b29yaXppcC1kZXYtdmlkZW9zIn0sIHsia2V5IjogInVwbG9hZHMvZmFtaWxpZXMvMS9zZXNzaW9ucy9hYmMubXA0In0sIHsieC1hbXotYWxnb3JpdGhtIjogIkFXUzQtSE1BQy1TSEEyNTYifSwgeyJ4LWFtei1jcmVkZW50aWFsIjogIkFLSUFJT1NGT0ROTjdFWEFNUExFLzIwMjYxMjAyL2FwLW5vcnRoZWFzdC0yL3MzL2F3czRfcmVxdWVzdCJ9LCB7IngtYW16LWRhdGUiOiAiMjAyNjEyMDJUMDkzMDAwWiJ9XX0=");
		assertThat(post.fields().get("x-amz-signature"))
			.isEqualTo("0284346df5e46c4551860034bc4be39d35cf70cd55de3ee2ab75e8f8b3cfeb65");
		assertThat(post.fields()).doesNotContainKey("x-amz-security-token");
	}

	@Test
	void 정책에는_파일_하나_크기_범위_형식_만료가_들어간다() {
		PresignedPost post = S3PostPolicySigner.presign(UPLOAD, new Credentials(ACCESS_KEY, SECRET_KEY, null), NOW);
		String policy = new String(Base64.getDecoder().decode(post.fields().get("policy")), StandardCharsets.UTF_8);

		assertThat(policy).contains("\"expiration\": \"2026-12-02T09:45:00Z\"")
			.contains("[\"content-length-range\", 1, 104857600]")
			.contains("{\"Content-Type\": \"video/mp4\"}")
			.contains("{\"bucket\": \"woorizip-dev-videos\"}")
			.contains("{\"key\": \"uploads/families/1/sessions/abc.mp4\"}");
	}

	@Test
	void 업로드_주소는_리전_주소이고_테스트_서버를_쓰면_경로_방식이다() {
		Credentials credentials = new Credentials(ACCESS_KEY, SECRET_KEY, null);
		assertThat(S3PostPolicySigner.presign(UPLOAD, credentials, NOW).url())
			.isEqualTo("https://woorizip-dev-videos.s3.ap-northeast-2.amazonaws.com/");

		Upload local = new Upload(UPLOAD.bucket(), UPLOAD.region(), UPLOAD.key(), UPLOAD.contentType(),
				UPLOAD.maxBytes(), UPLOAD.expiresIn(), URI.create("http://localhost:9090/"));
		assertThat(S3PostPolicySigner.presign(local, credentials, NOW).url())
			.isEqualTo("http://localhost:9090/woorizip-dev-videos");
	}

	@Test
	void 정책의_문자열은_python_json_dumps와_같게_쓴다() {
		assertThat(S3PostPolicySigner.Json.string("a\"b\\c/d+e=")).isEqualTo("\"a\\\"b\\\\c/d+e=\"");
		assertThat(S3PostPolicySigner.Json.string("가")).isEqualTo("\"\\uac00\"");
	}

}
