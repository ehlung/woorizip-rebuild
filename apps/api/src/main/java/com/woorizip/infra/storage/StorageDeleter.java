package com.woorizip.infra.storage;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * S3 파일을 삭제 작업으로 지운다 (03-architecture 9장, docs/plans/answers.md "PR 2-2").
 *
 * <p>DB와 S3는 한 트랜잭션으로 묶을 수 없으므로, 지울 경로를 DB에 작업으로 남기고 스케줄러가 재시도하며 지운다. 작업을
 * 잡을 때 다음 실행 시각을 미뤄 두고 커밋한 뒤 S3에서 지운다. S3 요청을 하는 동안 DB 잠금을 잡지 않고, 서버가 도중에
 * 멈추면 미뤄 둔 시각에 다시 한다.
 */
@Service
public class StorageDeleter {

	/** 잡은 작업을 끝내지 못하고 서버가 멈췄을 때 다시 잡히기까지의 시간. */
	static final Duration CLAIM_HOLD = Duration.ofMinutes(10);

	/** 스케줄러 한 번에 처리하는 작업 수. 남은 작업은 다음 실행에서 처리한다. */
	static final int MAX_PER_RUN = 50;

	private static final Logger log = LoggerFactory.getLogger(StorageDeleter.class);

	private final StorageDeletionRepository deletions;

	private final VideoStorage storage;

	private final TransactionTemplate transaction;

	private final Clock clock;

	StorageDeleter(StorageDeletionRepository deletions, VideoStorage storage, TransactionTemplate transaction,
			Clock clock) {
		this.deletions = deletions;
		this.storage = storage;
		this.transaction = transaction;
		this.clock = clock;
	}

	/**
	 * 경로를 지울 작업을 부르는 쪽의 트랜잭션에 함께 저장한다. 바로 한 번, {@code deleteAgainAfter} 뒤에 한 번 더 지운다.
	 * 두 번째는 취소된 워커가 늦게 올린 파일을 지우기 위해서다(03-architecture 9장).
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void schedule(String prefix, Instant now, Duration deleteAgainAfter) {
		this.deletions.save(new StorageDeletion(prefix, now, now));
		this.deletions.save(new StorageDeletion(prefix, now.plus(deleteAgainAfter), now));
	}

	/** 시각이 된 작업을 처리한다. 지운 작업 수를 돌려준다. */
	public int runDue() {
		int done = 0;
		for (int i = 0; i < MAX_PER_RUN; i++) {
			Instant now = this.clock.instant();
			Claimed claimed = this.transaction.execute(status -> this.deletions.lockNextDue(now).map(deletion -> {
				deletion.claim(now.plus(CLAIM_HOLD));
				return new Claimed(deletion.getId(), deletion.getPrefix());
			}).orElse(null));
			if (claimed == null) {
				break;
			}
			try {
				this.storage.deletePrefix(claimed.prefix());
				this.transaction.executeWithoutResult(status -> this.deletions.deleteById(claimed.id()));
				done++;
			}
			catch (RuntimeException ex) {
				log.warn("S3 경로를 지우지 못해 다시 시도한다: {}", claimed.prefix(), ex);
				this.transaction.executeWithoutResult(status -> this.deletions.findById(claimed.id())
					.ifPresent(deletion -> deletion.failed(this.clock.instant(), ex.toString())));
			}
		}
		return done;
	}

	private record Claimed(long id, String prefix) {
	}

}
