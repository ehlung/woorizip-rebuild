package com.woorizip.infra.storage;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import com.woorizip.infra.storage.S3PostPolicySigner.Credentials;
import com.woorizip.infra.storage.S3PostPolicySigner.PresignedPost;
import com.woorizip.infra.storage.S3PostPolicySigner.Upload;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * 영상 버킷에 대한 서버의 일. 서버는 영상 파일을 직접 받거나 보내지 않는다(ADR 0003). 앱과 워커가 쓸 서명된 주소를
 * 만들고, 파일이 있는지 보고, S3 안에서 복사하고 지운다.
 */
@Component
public class VideoStorage {

	private final S3Client s3;

	private final AwsCredentialsProvider credentials;

	private final StorageProperties properties;

	VideoStorage(S3Client s3, AwsCredentialsProvider credentials, StorageProperties properties) {
		this.s3 = s3;
		this.credentials = credentials;
		this.properties = properties;
	}

	/** {@code key} 하나에 정해진 형식과 크기의 파일만 올릴 수 있는 업로드 폼을 만든다. */
	public PresignedPost presignUpload(String key, String contentType, long maxBytes, Duration expiresIn,
			Instant now) {
		Upload upload = new Upload(this.properties.bucket(), this.properties.region(), key, contentType, maxBytes,
				expiresIn, this.properties.endpoint());
		return S3PostPolicySigner.presign(upload, currentCredentials(), now);
	}

	/** 파일의 크기와 형식. 없으면 비어 있다. */
	public Optional<StoredObject> find(String key) {
		try {
			HeadObjectResponse head = this.s3.headObject(request -> request.bucket(this.properties.bucket()).key(key));
			return Optional.of(new StoredObject(head.contentLength(), head.contentType()));
		}
		catch (NoSuchKeyException ex) {
			return Optional.empty();
		}
		catch (S3Exception ex) {
			// HEAD 응답에는 본문이 없어 SDK가 NoSuchKey를 알아보지 못하고 404만 줄 때가 있다.
			if (ex.statusCode() == 404) {
				return Optional.empty();
			}
			throw ex;
		}
	}

	/** S3 안에서 복사한다. 형식(Content-Type)도 함께 복사된다. 같은 키로 다시 복사해도 결과는 같다. */
	public void copy(String fromKey, String toKey) {
		String bucket = this.properties.bucket();
		this.s3.copyObject(request -> request.sourceBucket(bucket)
			.sourceKey(fromKey)
			.destinationBucket(bucket)
			.destinationKey(toKey));
	}

	/** 지운다. 없는 키여도 오류가 나지 않는다. */
	public void delete(String key) {
		this.s3.deleteObject(request -> request.bucket(this.properties.bucket()).key(key));
	}

	/** 운영의 IAM 역할 자격 증명은 바뀌므로 서명할 때마다 읽는다. */
	private Credentials currentCredentials() {
		AwsCredentials resolved = this.credentials.resolveCredentials();
		String token = (resolved instanceof AwsSessionCredentials session) ? session.sessionToken() : null;
		return new Credentials(resolved.accessKeyId(), resolved.secretAccessKey(), token);
	}

	public record StoredObject(long size, String contentType) {
	}

}
