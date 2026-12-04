package com.woorizip.infra.push;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

/**
 * 실제로 보내지 않고 보낸 알림을 기록하는 가짜 발송 (ADR 0016). local과 test 프로필에서만 쓰고 운영 설정으로는 켤 수
 * 없다. 테스트는 실패, 무효 토큰, 영수증(push receipt) 오류를 흉내 낸다.
 */
@Component
@Conditional(PushGatewayConditions.UseFake.class)
public class FakePushGateway implements PushGateway {

	private static final Logger log = LoggerFactory.getLogger(FakePushGateway.class);

	private final List<PushMessage> sent = new ArrayList<>();

	private final Set<String> unregistered = new HashSet<>();

	private final Map<String, PushReceipt> receipts = new HashMap<>();

	private final AtomicInteger failuresToSimulate = new AtomicInteger();

	private volatile boolean failRetryable = true;

	@Override
	public synchronized List<PushTicket> send(List<PushMessage> messages) {
		if (this.failuresToSimulate.getAndUpdate(n -> Math.max(0, n - 1)) > 0) {
			throw new PushRequestException("가짜 발송 실패(테스트용)", this.failRetryable, null);
		}
		List<PushTicket> tickets = new ArrayList<>();
		for (PushMessage message : messages) {
			if (this.unregistered.contains(message.to())) {
				tickets.add(PushTicket.rejected(PushTicket.DEVICE_NOT_REGISTERED, "가짜 무효 토큰"));
				continue;
			}
			this.sent.add(message);
			String ticketId = UUID.randomUUID().toString();
			this.receipts.putIfAbsent(ticketId, new PushReceipt(null, null));
			tickets.add(PushTicket.accepted(ticketId));
			log.info("가짜 푸시 발송: to={}, title={}, body={}, data={}", message.to(), message.title(), message.body(),
					message.data());
		}
		return tickets;
	}

	@Override
	public synchronized Map<String, PushReceipt> receipts(List<String> ticketIds) {
		Map<String, PushReceipt> found = new HashMap<>();
		for (String id : ticketIds) {
			if (this.receipts.containsKey(id)) {
				found.put(id, this.receipts.get(id));
			}
		}
		return found;
	}

	/** 그 토큰으로 보낸 알림, 보낸 순서대로(테스트용). */
	public synchronized List<PushMessage> sentTo(String token) {
		return this.sent.stream().filter(message -> message.to().equals(token)).toList();
	}

	/** 다음 {@code count}번의 요청을 통째로 실패시킨다(테스트용). */
	public void failNext(int count, boolean retryable) {
		this.failRetryable = retryable;
		this.failuresToSimulate.set(count);
	}

	/** 이 토큰으로 보내면 티켓(push ticket)이 {@code DeviceNotRegistered}다(테스트용). */
	public synchronized void unregister(String token) {
		this.unregistered.add(token);
	}

	/** 이 티켓의 영수증을 {@code DeviceNotRegistered}로 바꾼다(테스트용). */
	public synchronized void receiptSaysUnregistered(String ticketId) {
		this.receipts.put(ticketId, new PushReceipt(PushTicket.DEVICE_NOT_REGISTERED, "가짜 무효 토큰"));
	}

	/** 이 티켓의 영수증이 아직 없게 한다(테스트용). */
	public synchronized void receiptMissing(String ticketId) {
		this.receipts.remove(ticketId);
	}

	public synchronized void reset() {
		this.sent.clear();
		this.unregistered.clear();
		this.failuresToSimulate.set(0);
	}

}
