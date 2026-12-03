package com.woorizip.infra.storage;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.woorizip.MutableClock;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * S3 삭제 작업의 재시도 (docs/plans/answers.md "PR 2-2", A-67). 지정한 경로를 지울 때만 일부러 실패하는 저장소로
 * 일시적인 S3 실패를 흉내 낸다.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, S3MockConfiguration.class,
		StorageDeleterTest.FlakyStorageConfiguration.class })
class StorageDeleterTest {

	@Autowired
	StorageDeleter deleter;

	@Autowired
	StorageDeletionRepository deletions;

	@Autowired
	FlakyVideoStorage storage;

	@Autowired
	S3Client s3;

	@Autowired
	StorageProperties properties;

	@Autowired
	MutableClock clock;

	@Autowired
	TransactionTemplate tx;

	@Autowired
	JdbcTemplate jdbc;

	@AfterEach
	void stopFailing() {
		this.storage.failures.clear();
	}

	@Test
	void A67_일시적으로_실패해도_간격을_두고_다시_지워_결국_지우고_이미_없는_경로는_성공으로_끝낸다() {
		String folder = newFolder();
		put(folder + "original.mp4");
		this.storage.failNext(folder, 2);
		Instant start = this.clock.instant();
		schedule(folder);

		runAll();
		assertThat(rowsOf(folder)).extracting(StorageDeletion::getAttempts).containsExactly(1, 0);
		assertThat(rowsOf(folder).get(0).getRunAfter()).isEqualTo(start.plus(Duration.ofMinutes(1)));
		assertThat(exists(folder + "original.mp4")).isTrue();

		// 다음 실행 시각 전에는 다시 하지 않는다.
		runAll();
		assertThat(rowsOf(folder).get(0).getAttempts()).isEqualTo(1);

		this.clock.advance(Duration.ofMinutes(1));
		runAll();
		assertThat(rowsOf(folder).get(0).getAttempts()).isEqualTo(2);
		assertThat(rowsOf(folder).get(0).getRunAfter()).isEqualTo(this.clock.instant().plus(Duration.ofMinutes(5)));

		this.clock.advance(Duration.ofMinutes(5));
		runAll();
		assertThat(exists(folder + "original.mp4")).isFalse();
		assertThat(rowsOf(folder)).extracting(StorageDeletion::getAttempts).containsExactly(0);

		// 두 번째 삭제는 이미 비어 있는 경로를 지운다. 지울 파일이 없어도 성공으로 끝낸다.
		this.clock.advance(Duration.ofMinutes(16));
		runAll();
		assertThat(rowsOf(folder)).isEmpty();
	}

	@Test
	void 잡은_뒤_지우기_전에_서버가_멈추면_10분_뒤_다시_잡아_지운다() {
		runAll();
		String folder = newFolder();
		put(folder + "original.mp4");
		schedule(folder);

		// 스케줄러가 작업을 잡아 커밋한 뒤 S3에 요청하기 전에 서버가 멈춘 상황
		Instant claimedAt = this.clock.instant();
		this.tx.executeWithoutResult(status -> this.deletions.lockNextDue(claimedAt)
			.ifPresent(deletion -> deletion.claim(claimedAt.plus(StorageDeleter.CLAIM_HOLD))));
		assertThat(rowsOf(folder)).extracting(StorageDeletion::getRunAfter)
			.contains(claimedAt.plus(Duration.ofMinutes(10)));

		runAll();
		assertThat(exists(folder + "original.mp4")).isTrue();

		this.clock.advance(Duration.ofMinutes(10));
		runAll();
		assertThat(exists(folder + "original.mp4")).isFalse();
	}

	@Test
	void DB도_버킷의_다른_곳을_가리키는_경로를_받지_않는다() {
		for (String prefix : List.of("", "families/", "families/1/videos/", "uploads/1/")) {
			assertThatThrownBy(() -> this.jdbc.update(
					"INSERT INTO storage_deletions (prefix, run_after, attempts, created_at) VALUES (?, now(), 0, now())",
					prefix))
				.isInstanceOf(DataIntegrityViolationException.class);
		}
	}

	private void runAll() {
		int done;
		do {
			done = this.deleter.runDue();
		}
		while (done > 0);
	}

	private void schedule(String prefix) {
		this.tx.executeWithoutResult(
				status -> this.deleter.schedule(prefix, this.clock.instant(), Duration.ofMinutes(16)));
	}

	private List<StorageDeletion> rowsOf(String prefix) {
		return this.deletions.findAll()
			.stream()
			.filter(deletion -> deletion.getPrefix().equals(prefix))
			.sorted((a, b) -> a.getRunAfter().compareTo(b.getRunAfter()))
			.toList();
	}

	private static String newFolder() {
		return "families/1/videos/" + UUID.randomUUID() + "/";
	}

	private void put(String key) {
		this.s3.putObject(request -> request.bucket(this.properties.bucket()).key(key).contentType("video/mp4"),
				RequestBody.fromString("video"));
	}

	private boolean exists(String key) {
		return this.s3.listObjectsV2(request -> request.bucket(this.properties.bucket()).prefix(key)).keyCount() > 0;
	}

	/** 지정한 경로를 정한 횟수만큼 지우지 못하는 저장소. 다른 경로는 그대로 지운다. */
	static class FlakyVideoStorage extends VideoStorage {

		final Map<String, AtomicInteger> failures = new ConcurrentHashMap<>();

		FlakyVideoStorage(S3Client s3, AwsCredentialsProvider credentials, StorageProperties properties,
				S3Presigner presigner) {
			super(s3, credentials, properties, presigner);
		}

		void failNext(String prefix, int count) {
			this.failures.put(prefix, new AtomicInteger(count));
		}

		@Override
		public int deletePrefix(String prefix) {
			AtomicInteger left = this.failures.get(prefix);
			if (left != null && left.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
				throw new IllegalStateException("테스트가 일부러 낸 S3 실패");
			}
			return super.deletePrefix(prefix);
		}

	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FlakyStorageConfiguration {

		@Bean
		@Primary
		FlakyVideoStorage flakyVideoStorage(S3Client s3, AwsCredentialsProvider credentials,
				StorageProperties properties, S3Presigner presigner) {
			return new FlakyVideoStorage(s3, credentials, properties, presigner);
		}

	}

}
