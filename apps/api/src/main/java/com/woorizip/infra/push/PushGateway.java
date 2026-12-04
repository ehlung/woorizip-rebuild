package com.woorizip.infra.push;

import java.util.List;
import java.util.Map;

/**
 * 푸시 알림을 실제로 보내는 곳 (03-architecture 7장). 로컬과 테스트는 {@link FakePushGateway}, 그 밖에는
 * {@link ExpoPushGateway}를 쓴다(docs/plans/push.md).
 */
public interface PushGateway {

	/** Expo가 한 요청에 받는 알림 수(Expo 문서 "HTTP/2 API"). */
	int MAX_MESSAGES = 100;

	/** 영수증(push receipt)을 한 요청에 확인할 수 있는 수(Expo 문서 "Request errors"의 PUSH_TOO_MANY_RECEIPTS). */
	int MAX_RECEIPTS = 1000;

	/**
	 * 알림을 보내고 보낸 순서대로 티켓(push ticket)을 돌려준다.
	 * @throws PushRequestException 요청 전체가 실패했을 때
	 */
	List<PushTicket> send(List<PushMessage> messages);

	/**
	 * 티켓 ID의 영수증. 아직 없거나 모르는 ID는 빠진다.
	 * @throws PushRequestException 요청 전체가 실패했을 때
	 */
	Map<String, PushReceipt> receipts(List<String> ticketIds);

}
