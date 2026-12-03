package com.woorizip.analysis.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * lease가 지난 분석 작업을 주기적으로 처리한다. 테스트는 이 스케줄을 끄고 {@link LeaseExpiry#expireDue()}를 직접
 * 부른다({@code woorizip.analysis.lease-expiry.enabled=false}).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "woorizip.analysis.lease-expiry.enabled", havingValue = "true", matchIfMissing = true)
class LeaseExpirySchedule {

	private final LeaseExpiry expiry;

	LeaseExpirySchedule(LeaseExpiry expiry) {
		this.expiry = expiry;
	}

	@Scheduled(fixedDelayString = "${woorizip.analysis.lease-expiry.delay-ms:30000}")
	void expire() {
		this.expiry.expireDue();
	}

}
