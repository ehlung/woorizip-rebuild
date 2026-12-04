package com.woorizip.notification.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.woorizip.infra.push.PushGateway;
import com.woorizip.infra.push.PushMessage;
import com.woorizip.infra.push.PushRequestException;
import com.woorizip.infra.push.PushTicket;
import com.woorizip.notification.domain.PushDelivery;
import com.woorizip.notification.domain.PushDeliveryRepository;
import com.woorizip.notification.domain.PushDeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 보낼 시각이 된 알림을 Expo 푸시 서비스로 보낸다 (03-architecture 7장, docs/plans/push.md "PR 1").
 *
 * <p>알림을 잡을 때 다음 시각을 미뤄 두고 커밋한 뒤 보낸다. 보내는 동안 DB 잠금을 잡지 않고, 서버가 도중에 멈추면 미뤄
 * 둔 시각에 다시 잡힌다. 받았으면 15분 뒤 영수증(push receipt)을 확인하고, 토큰이 무효면 기기를 지우고, 요청 전체가 일시적으로
 * 실패하면 간격을 두고 다시 보낸다.
 */
@Service
public class PushDispatcher {

	/** 잡은 알림을 끝내지 못하고 서버가 멈췄을 때 다시 잡히기까지의 시간. */
	static final Duration CLAIM_HOLD = Duration.ofMinutes(10);

	/** 스케줄러 한 번에 보내는 요청 수. 남은 알림은 다음 실행에서 보낸다. */
	static final int MAX_REQUESTS_PER_RUN = 10;

	private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);

	private final PushDeliveryRepository deliveries;

	private final PushDeviceRepository devices;

	private final PushGateway gateway;

	private final TransactionTemplate transaction;

	private final Clock clock;

	PushDispatcher(PushDeliveryRepository deliveries, PushDeviceRepository devices, PushGateway gateway,
			TransactionTemplate transaction, Clock clock) {
		this.deliveries = deliveries;
		this.devices = devices;
		this.gateway = gateway;
		this.transaction = transaction;
		this.clock = clock;
	}

	/** 보낼 시각이 된 알림을 보내고, 처리한 수를 돌려준다. */
	public int dispatchDue() {
		int handled = 0;
		for (int request = 0; request < MAX_REQUESTS_PER_RUN; request++) {
			List<Claimed> claimed = this.transaction.execute(status -> claim(this.clock.instant()));
			if (claimed.isEmpty()) {
				break;
			}
			List<PushTicket> tickets = null;
			PushRequestException failure = null;
			try {
				tickets = this.gateway.send(claimed.stream().map(Claimed::message).toList());
			}
			catch (PushRequestException ex) {
				failure = ex;
			}
			catch (RuntimeException ex) {
				failure = new PushRequestException(ex.toString(), true, ex);
			}
			if (failure != null) {
				log.warn("푸시 알림을 보내지 못했다(다시 보낼지: {})", failure.isRetryable(), failure);
			}
			List<PushTicket> received = tickets;
			PushRequestException failed = failure;
			this.transaction.executeWithoutResult(status -> record(claimed, received, failed, this.clock.instant()));
			handled += claimed.size();
			if (claimed.size() < PushGateway.MAX_MESSAGES) {
				break;
			}
		}
		return handled;
	}

	private List<Claimed> claim(Instant now) {
		List<PushDelivery> due = this.deliveries.lockDue(now, PushGateway.MAX_MESSAGES);
		// 기기를 한 번에 읽어 알림마다 기기를 따로 읽지 않는다.
		this.devices.findAllById(due.stream().map(delivery -> delivery.getDevice().getId()).collect(Collectors.toSet()));
		return due.stream().map(delivery -> {
			delivery.claim(now.plus(CLAIM_HOLD));
			return new Claimed(delivery.getId(), delivery.getDevice().getId(), new PushMessage(
					delivery.getDevice().getToken(), delivery.getTitle(), delivery.getBody(), delivery.getData()));
		}).toList();
	}

	private void record(List<Claimed> claimed, List<PushTicket> tickets, PushRequestException failure, Instant now) {
		Map<Long, PushDelivery> byId = this.deliveries.findAllById(claimed.stream().map(Claimed::deliveryId).toList())
			.stream()
			.collect(Collectors.toMap(PushDelivery::getId, Function.identity()));
		Set<Long> unregistered = new HashSet<>();
		for (int i = 0; i < claimed.size(); i++) {
			PushDelivery delivery = byId.get(claimed.get(i).deliveryId());
			if (delivery == null) {
				// 보내는 사이에 기기가 해제되어 함께 지워졌다.
				continue;
			}
			if (failure != null) {
				if (failure.isRetryable()) {
					delivery.retryLater(now, failure.getMessage());
				}
				else {
					delivery.failed(now, failure.getMessage());
				}
				continue;
			}
			PushTicket ticket = tickets.get(i);
			if (ticket.ok()) {
				delivery.sent(ticket.id(), now);
			}
			else if (ticket.deviceNotRegistered()) {
				// 기기를 지우면 이 알림도 함께 지워진다. 지울 행은 바꾸지 않는다.
				unregistered.add(claimed.get(i).deviceId());
			}
			else {
				delivery.failed(now, ticket.error() + ": " + ticket.message());
			}
		}
		if (!unregistered.isEmpty()) {
			this.deliveries.flush();
			this.devices.deleteAllByIds(unregistered);
		}
	}

	private record Claimed(long deliveryId, long deviceId, PushMessage message) {
	}

}
