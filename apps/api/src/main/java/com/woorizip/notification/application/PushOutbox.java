package com.woorizip.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import com.woorizip.notification.domain.PushDeliveryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 알림을 원인과 같은 트랜잭션에 발송 작업으로 저장한다 (03-architecture 7장). 원인이 롤백되면 알림도 없고, 커밋되면
 * 알림이 사라지지 않는다. 보내기는 {@link PushDispatcher}가 한다.
 */
@Service
public class PushOutbox {

	private final PushDeliveryRepository deliveries;

	private final JsonMapper json;

	private final Clock clock;

	PushOutbox(PushDeliveryRepository deliveries, JsonMapper json, Clock clock) {
		this.deliveries = deliveries;
		this.json = json;
		this.clock = clock;
	}

	/**
	 * 구성원들의 기기마다 알림을 저장한다. 같은 원인으로 이미 저장한 기기는 건너뛴다.
	 * @param sendAfter 이 시각 이후에 보낸다(예: 새 질문 알림은 오전 8시)
	 * @return 저장한 수
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public int enqueue(PushNotice notice, Collection<Long> memberIds, Instant sendAfter) {
		if (memberIds.isEmpty()) {
			return 0;
		}
		return this.deliveries.enqueue(notice.causeKey(), notice.title(), notice.body(),
				this.json.writeValueAsString(notice.data()), List.copyOf(memberIds), sendAfter, this.clock.instant());
	}

	/**
	 * 보낼 알림 하나.
	 * @param causeKey 원인. 같은 원인과 같은 기기로는 한 번만 만든다(예: {@code NEW_QUESTION:42})
	 * @param data 알림을 눌렀을 때 앱이 열 화면과 가족 ID(03-architecture 7장)
	 */
	public record PushNotice(String causeKey, String title, String body, Map<String, String> data) {
	}

}
