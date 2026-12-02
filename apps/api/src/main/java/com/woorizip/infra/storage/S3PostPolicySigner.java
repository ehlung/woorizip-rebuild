package com.woorizip.infra.storage;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * S3에 브라우저 폼(POST) 방식으로 파일 하나를 올릴 수 있는 서명된 정책을 만든다 (ADR 0003, docs/plans/answers.md).
 *
 * <p>AWS SDK for Java 2.x는 POST 방식 서명을 만들어 주지 않아(aws-sdk-java-v2#1493) 직접 만든다. 정책의 모양과 조건
 * 순서, 서명 절차는 AWS 공식 Python SDK(botocore)의 {@code generate_presigned_post}와 {@code S3SigV4PostAuth}를
 * 따른다. 같은 입력이면 botocore와 정책과 서명값이 글자까지 같은지 테스트로 확인한다.
 *
 * <p>정책은 파일 하나(key), 크기 범위(1바이트부터 상한까지), 형식(Content-Type)을 조건으로 건다. 조건에 맞지 않거나
 * 만료된 업로드는 S3가 거부한다. 실제로 거부되는지는 개발용 버킷에서 확인한다(A-08, A-09).
 */
public final class S3PostPolicySigner {

	static final String ALGORITHM = "AWS4-HMAC-SHA256";

	private static final DateTimeFormatter AMZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
		.withZone(ZoneOffset.UTC);

	private static final DateTimeFormatter EXPIRATION = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'")
		.withZone(ZoneOffset.UTC);

	private S3PostPolicySigner() {
	}

	/**
	 * 업로드 폼에 담을 값들을 만든다. 앱은 {@link PresignedPost#fields()}를 순서대로 폼에 넣고, 마지막에 파일을 넣어
	 * {@link PresignedPost#url()}로 보낸다.
	 */
	public static PresignedPost presign(Upload upload, Credentials credentials, Instant now) {
		Instant signedAt = now.truncatedTo(ChronoUnit.SECONDS);
		String amzDate = AMZ_DATE.format(signedAt);
		String date = amzDate.substring(0, 8);
		String credential = credentials.accessKeyId() + "/" + date + "/" + upload.region() + "/s3/aws4_request";
		Instant expiresAt = signedAt.plus(upload.expiresIn());

		List<String> conditions = new ArrayList<>();
		conditions.add(Json.array(Json.string("content-length-range"), "1", Long.toString(upload.maxBytes())));
		conditions.add(Json.object("Content-Type", upload.contentType()));
		conditions.add(Json.object("bucket", upload.bucket()));
		conditions.add(Json.object("key", upload.key()));
		conditions.add(Json.object("x-amz-algorithm", ALGORITHM));
		conditions.add(Json.object("x-amz-credential", credential));
		conditions.add(Json.object("x-amz-date", amzDate));
		if (credentials.sessionToken() != null) {
			conditions.add(Json.object("x-amz-security-token", credentials.sessionToken()));
		}
		String policyJson = "{" + Json.string("expiration") + ": " + Json.string(EXPIRATION.format(expiresAt)) + ", "
				+ Json.string("conditions") + ": [" + String.join(", ", conditions) + "]}";
		String policy = Base64.getEncoder().encodeToString(policyJson.getBytes(StandardCharsets.UTF_8));

		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("Content-Type", upload.contentType());
		fields.put("key", upload.key());
		fields.put("x-amz-algorithm", ALGORITHM);
		fields.put("x-amz-credential", credential);
		fields.put("x-amz-date", amzDate);
		if (credentials.sessionToken() != null) {
			fields.put("x-amz-security-token", credentials.sessionToken());
		}
		fields.put("policy", policy);
		fields.put("x-amz-signature", signature(credentials.secretAccessKey(), date, upload.region(), policy));
		return new PresignedPost(url(upload), fields, expiresAt);
	}

	/**
	 * Signature Version 4 서명. "AWS4"+비밀키에서 시작해 날짜, 리전, 서비스(s3), "aws4_request"로 HMAC-SHA256을 이어
	 * 서명 키를 만들고, 그 키로 base64 정책을 서명한다(botocore {@code SigV4Auth.signature}).
	 */
	static String signature(String secretAccessKey, String date, String region, String stringToSign) {
		byte[] key = hmac(("AWS4" + secretAccessKey).getBytes(StandardCharsets.UTF_8), date);
		key = hmac(key, region);
		key = hmac(key, "s3");
		key = hmac(key, "aws4_request");
		return HexFormat.of().formatHex(hmac(key, stringToSign));
	}

	private static String url(Upload upload) {
		if (upload.endpoint() != null) {
			// 테스트용 S3 호환 서버는 경로 방식 주소를 쓴다.
			return upload.endpoint().toString().replaceAll("/+$", "") + "/" + upload.bucket();
		}
		return "https://" + upload.bucket() + ".s3." + upload.region() + ".amazonaws.com/";
	}

	private static byte[] hmac(byte[] key, String message) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key, "HmacSHA256"));
			return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
		}
		catch (GeneralSecurityException ex) {
			throw new IllegalStateException("HmacSHA256을 쓸 수 없다", ex);
		}
	}

	/**
	 * 올릴 파일 하나의 조건.
	 *
	 * @param endpoint 비어 있으면 AWS S3의 리전 주소를 쓴다. 테스트용 S3 호환 서버를 쓸 때만 넣는다
	 */
	public record Upload(String bucket, String region, String key, String contentType, long maxBytes,
			Duration expiresIn, URI endpoint) {
	}

	/** 서명에 쓸 자격 증명. 운영에서는 IAM 역할의 임시 자격 증명이라 세션 토큰이 있다. */
	public record Credentials(String accessKeyId, String secretAccessKey, String sessionToken) {
	}

	/** 업로드 폼. 앱은 fields를 순서대로 넣고 파일을 마지막에 넣는다. */
	public record PresignedPost(String url, Map<String, String> fields, Instant expiresAt) {
	}

	/**
	 * botocore가 쓰는 Python {@code json.dumps} 기본 모양(쉼표와 쌍점 뒤 공백, ASCII 밖 글자는 \\uXXXX)으로 정책을
	 * 쓴다. 모양이 같아야 같은 입력에서 botocore와 같은 서명이 나와 테스트로 비교할 수 있다.
	 */
	static final class Json {

		private Json() {
		}

		static String object(String name, String value) {
			return "{" + string(name) + ": " + string(value) + "}";
		}

		static String array(String... jsonValues) {
			return "[" + String.join(", ", jsonValues) + "]";
		}

		static String string(String value) {
			StringBuilder json = new StringBuilder(value.length() + 2).append('"');
			for (char c : value.toCharArray()) {
				switch (c) {
					case '"' -> json.append("\\\"");
					case '\\' -> json.append("\\\\");
					case '\n' -> json.append("\\n");
					case '\r' -> json.append("\\r");
					case '\t' -> json.append("\\t");
					case '\b' -> json.append("\\b");
					case '\f' -> json.append("\\f");
					default -> {
						if (c < 0x20 || c > 0x7e) {
							json.append(String.format("\\u%04x", (int) c));
						}
						else {
							json.append(c);
						}
					}
				}
			}
			return json.append('"').toString();
		}

	}

}
