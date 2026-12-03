package com.woorizip.infra.storage;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 시각이 된 S3 삭제 작업을 주기적으로 처리한다. 테스트는 이 스케줄을 끄고 {@link StorageDeleter#runDue()}를 직접
 * 부른다({@code woorizip.storage.deleter.enabled=false}).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "woorizip.storage.deleter.enabled", havingValue = "true", matchIfMissing = true)
class StorageDeletionSchedule {

	private final StorageDeleter deleter;

	StorageDeletionSchedule(StorageDeleter deleter) {
		this.deleter = deleter;
	}

	@Scheduled(fixedDelayString = "${woorizip.storage.deleter.delay-ms:60000}")
	void delete() {
		this.deleter.runDue();
	}

}
