package com.woorizip.notification.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.woorizip.infra.push.PushGateway;
import com.woorizip.infra.push.PushReceipt;
import com.woorizip.infra.push.PushRequestException;
import com.woorizip.notification.domain.PushDelivery;
import com.woorizip.notification.domain.PushDeliveryRepository;
import com.woorizip.notification.domain.PushDeviceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 보낸 알림의 영수증(push receipt)을 확인해 무효가 된 기기를 지우고, 끝난 지 오래된 알림을 지운다 (Expo 문서 "Push receipts",
 * docs/plans/push.md "PR 1").
 *
 * <p>영수증은 보낸 지 15분 뒤 확인하고, Expo는 24시간 뒤 영수증을 지운다. 그때까지 영수증이 없으면 확인을 끝낸다.
 */
@Service
public class PushReceiptChecker {

	/** Expo가 영수증을 지우는 시간(Expo 문서 "Push receipts"). */
	static final Duration RECEIPT_RETENTION = Duration.ofHours(24);

	/** 끝난 알림을 남겨 두는 시간. 알림 문구에 가족의 이름이 들어 있다. */
	static final Duration KEEP_FINISHED = Duration.ofDays(7);

	private static final Logger log = LoggerFactory.getLogger(PushReceiptChecker.class);

	private final PushDeliveryRepository deliveries;

	private final PushDeviceRepository devices;

	private final PushGateway gateway;

	private final TransactionTemplate transaction;

	private final Clock clock;

	PushReceiptChecker(PushDeliveryRepository deliveries, PushDeviceRepository devices, PushGateway gateway,
			TransactionTemplate transaction, Clock clock) {
		this.deliveries = deliveries;
		this.devices = devices;
		this.gateway = gateway;
		this.transaction = transaction;
		this.clock = clock;
	}

	/** 영수증을 확인하고, 확인을 끝낸 수를 돌려준다. */
	public int checkDue() {
		List<Due> due = this.transaction.execute(status -> this.deliveries
			.lockReceiptsDue(this.clock.instant(), PushGateway.MAX_RECEIPTS)
			.stream()
			.map(delivery -> new Due(delivery.getId(), delivery.getTicketId(), delivery.getDevice().getId(),
					delivery.getFinishedAt()))
			.toList());
		if (due.isEmpty()) {
			return 0;
		}
		Map<String, PushReceipt> receipts;
		try {
			receipts = this.gateway.receipts(due.stream().map(Due::ticketId).toList());
		}
		catch (PushRequestException ex) {
			log.warn("푸시 영수증을 확인하지 못해 다음에 다시 확인한다", ex);
			return 0;
		}
		return this.transaction.execute(status -> record(due, receipts, this.clock.instant()));
	}

	/** 끝난 지 7일이 지난 알림을 지우고, 지운 수를 돌려준다. */
	public int deleteOldFinished() {
		return this.transaction
			.execute(status -> this.deliveries.deleteFinishedBefore(this.clock.instant().minus(KEEP_FINISHED)));
	}

	private int record(List<Due> due, Map<String, PushReceipt> receipts, Instant now) {
		Set<Long> unregistered = new HashSet<>();
		int checked = 0;
		for (Due item : due) {
			PushReceipt receipt = receipts.get(item.ticketId());
			if (receipt != null && receipt.deviceNotRegistered()) {
				unregistered.add(item.deviceId());
				checked++;
				continue;
			}
			if (receipt == null && now.isBefore(item.sentAt().plus(RECEIPT_RETENTION))) {
				// 아직 영수증이 없다. 다음에 다시 확인한다.
				continue;
			}
			if (receipt == null) {
				log.warn("24시간이 지나도록 푸시 영수증이 없다: ticket={}", item.ticketId());
			}
			else if (receipt.error() != null) {
				log.warn("푸시 영수증 오류: ticket={}, error={}, message={}", item.ticketId(), receipt.error(),
						receipt.message());
			}
			this.deliveries.findById(item.deliveryId()).ifPresent(delivery -> delivery.receiptChecked(now));
			checked++;
		}
		if (!unregistered.isEmpty()) {
			this.deliveries.flush();
			this.devices.deleteAllByIds(unregistered);
		}
		return checked;
	}

	private record Due(long deliveryId, String ticketId, long deviceId, Instant sentAt) {
	}

}
