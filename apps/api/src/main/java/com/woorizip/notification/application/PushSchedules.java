package com.woorizip.notification.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 알림 발송과 영수증(push receipt) 확인을 주기적으로 한다. 테스트는 이 스케줄을 끄고 직접 부른다
 * ({@code woorizip.push.scheduler.enabled=false}).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "woorizip.push.scheduler.enabled", havingValue = "true", matchIfMissing = true)
class PushSchedules {

	private final PushDispatcher dispatcher;

	private final PushReceiptChecker receipts;

	PushSchedules(PushDispatcher dispatcher, PushReceiptChecker receipts) {
		this.dispatcher = dispatcher;
		this.receipts = receipts;
	}

	@Scheduled(fixedDelayString = "${woorizip.push.dispatcher.delay-ms:5000}")
	void dispatch() {
		this.dispatcher.dispatchDue();
	}

	@Scheduled(fixedDelayString = "${woorizip.push.receipts.delay-ms:60000}")
	void checkReceipts() {
		this.receipts.checkDue();
		this.receipts.deleteOldFinished();
	}

}
