package com.woorizip.infra.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.woorizip.infra.storage.S3PostPolicySigner.Credentials;
import com.woorizip.infra.storage.S3PostPolicySigner.PresignedPost;
import com.woorizip.infra.storage.S3PostPolicySigner.Upload;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

/**
 * 실제 S3 버킷에서 POST 방식 업로드의 조건과 만료가 막히는지 확인한다 (A-08, A-09, ADR 0016의 "S3 고유 동작").
 *
 * <p>환경 변수 {@code WOORIZIP_S3_TEST_BUCKET}이 있을 때만 돈다. 평소 테스트와 PR CI에서는 건너뛴다. 자격 증명은 AWS
 * SDK의 기본 순서(환경 변수, {@code AWS_PROFILE}의 {@code aws login} 세션 등)로 읽는다. 저장소에 키를 두지 않는다.
 * 개발용 버킷과 로그인 방식은 docs/plans/answers.md "정한 것"에 있다.
 *
 * <pre>
 * aws login --profile woorizip-dev
 * AWS_PROFILE=woorizip-dev WOORIZIP_S3_TEST_BUCKET=woorizip-dev-videos ./gradlew test --tests '*S3PostPolicyRealBucketTest'
 * </pre>
 *
 * <p>100MB를 넘는 파일을 실제로 올리지 않도록, 이 테스트에서는 크기 상한을 1KB로 둔다. 막혀야 하는 경우는 응답 코드가
 * 성공이 아니고, S3가 돌려준 이유가 그 조건이고, 버킷에 파일이 생기지 않았는지로 판단한다.
 */
@EnabledIfEnvironmentVariable(named = "WOORIZIP_S3_TEST_BUCKET", matches = ".+")
class S3PostPolicyRealBucketTest {

	private static final long MAX_BYTES = 1024;

	private static final String PREFIX = "post-policy-test/" + UUID.randomUUID() + "/";

	private static String bucket;

	private static Region region;

	private static S3Client s3;

	private static Credentials credentials;

	private final HttpClient http = HttpClient.newHttpClient();

	@BeforeAll
	static void connect() {
		bucket = System.getenv("WOORIZIP_S3_TEST_BUCKET");
		region = Region.of(System.getenv().getOrDefault("WOORIZIP_S3_TEST_REGION", "ap-northeast-2"));
		DefaultCredentialsProvider provider = DefaultCredentialsProvider.builder().build();
		AwsCredentials resolved = provider.resolveCredentials();
		String token = (resolved instanceof AwsSessionCredentials session) ? session.sessionToken() : null;
		credentials = new Credentials(resolved.accessKeyId(), resolved.secretAccessKey(), token);
		s3 = S3Client.builder().region(region).credentialsProvider(provider).build();
	}

	@AfterAll
	static void cleanUp() {
		if (s3 == null) {
			return;
		}
		s3.listObjectsV2Paginator(request -> request.bucket(bucket).prefix(PREFIX))
			.contents()
			.forEach(object -> s3.deleteObject(request -> request.bucket(bucket).key(object.key())));
		s3.close();
	}

	@Test
	void 조건에_맞는_파일은_올라간다() throws Exception {
		String key = PREFIX + "ok.mp4";
		HttpResponse<String> response = post(presign(key, Duration.ofMinutes(15)), "video/mp4", key, bytes(100));

		assertThat(response.statusCode()).as(response.body()).isBetween(200, 299);
		assertThat(exists(key)).isTrue();
	}

	@Test
	void A08_크기_상한보다_큰_파일은_막힌다() throws Exception {
		String key = PREFIX + "too-large.mp4";
		HttpResponse<String> response = post(presign(key, Duration.ofMinutes(15)), "video/mp4", key,
				bytes((int) MAX_BYTES + 1));

		assertBlocked(response, key, "<Code>EntityTooLarge</Code>");
	}

	@Test
	void A08_mp4가_아닌_형식은_막힌다() throws Exception {
		String key = PREFIX + "wrong-type.mp4";
		HttpResponse<String> response = post(presign(key, Duration.ofMinutes(15)), "image/png", key, bytes(100));

		assertBlocked(response, key, "Policy Condition failed: [\"eq\", \"$Content-Type\", \"video/mp4\"]");
	}

	@Test
	void A08_지정된_파일_외의_경로에는_올릴_수_없다() throws Exception {
		String key = PREFIX + "issued.mp4";
		String other = PREFIX + "other.mp4";
		HttpResponse<String> response = post(presign(key, Duration.ofMinutes(15)), "video/mp4", other, bytes(100));

		assertBlocked(response, other, "Policy Condition failed: [\"eq\", \"$key\", \"" + key + "\"]");
	}

	@Test
	void A09_만료된_주소로는_올릴_수_없다() throws Exception {
		String key = PREFIX + "expired.mp4";
		PresignedPost post = presign(key, Duration.ofSeconds(1));
		Thread.sleep(Duration.ofSeconds(3));

		assertBlocked(post(post, "video/mp4", key, bytes(100)), key, "Policy expired");
	}

	private static PresignedPost presign(String key, Duration expiresIn) {
		return S3PostPolicySigner.presign(new Upload(bucket, region.id(), key, "video/mp4", MAX_BYTES, expiresIn, null),
				credentials, Instant.now());
	}

	/** 응답 코드만 보면 서명 오류처럼 다른 이유로 막혀도 통과하므로, S3가 돌려준 이유까지 확인한다. */
	private void assertBlocked(HttpResponse<String> response, String key, String reason) {
		assertThat(response.statusCode()).as(response.body()).isGreaterThanOrEqualTo(400);
		assertThat(response.body()).contains(reason);
		assertThat(exists(key)).isFalse();
	}

	private static boolean exists(String key) {
		try {
			s3.headObject(request -> request.bucket(bucket).key(key));
			return true;
		}
		catch (NoSuchKeyException ex) {
			return false;
		}
		catch (software.amazon.awssdk.services.s3.model.S3Exception ex) {
			if (ex.statusCode() == 404) {
				return false;
			}
			throw ex;
		}
	}

	/** 서명된 값은 그대로 두고, 바꾸고 싶은 형식과 경로만 바꿔 폼을 보낸다. 파일은 마지막에 넣는다. */
	private HttpResponse<String> post(PresignedPost post, String contentType, String key, byte[] file)
			throws Exception {
		String boundary = "----woorizip" + UUID.randomUUID();
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		for (Map.Entry<String, String> field : post.fields().entrySet()) {
			String value = switch (field.getKey()) {
				case "Content-Type" -> contentType;
				case "key" -> key;
				default -> field.getValue();
			};
			write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + field.getKey()
					+ "\"\r\n\r\n" + value + "\r\n");
		}
		write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"answer.mp4\"\r\n"
				+ "Content-Type: " + contentType + "\r\n\r\n");
		body.write(file);
		write(body, "\r\n--" + boundary + "--\r\n");
		HttpRequest request = HttpRequest.newBuilder(URI.create(post.url()))
			.header("Content-Type", "multipart/form-data; boundary=" + boundary)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
			.build();
		return this.http.send(request, HttpResponse.BodyHandlers.ofString());
	}

	private static void write(ByteArrayOutputStream out, String text) {
		out.writeBytes(text.getBytes(StandardCharsets.UTF_8));
	}

	private static byte[] bytes(int size) {
		return new byte[size];
	}

}
