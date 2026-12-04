package com.woorizip.notification.domain;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PushDeliveryRepository extends JpaRepository<PushDelivery, Long> {

	/**
	 * 이 구성원들의 기기마다 알림을 하나씩 만든다. 같은 원인으로 이미 만든 기기는 건너뛴다. 원인의 트랜잭션 안에서 부른다.
	 * @return 만든 수
	 */
	@Modifying
	@Query(value = """
			INSERT INTO push_deliveries (device_id, cause_key, title, body, data, status, send_after, attempts, created_at)
			SELECT d.id, :causeKey, :title, :body, CAST(:data AS JSONB), 'PENDING', :sendAfter, 0, :now
			FROM push_devices d WHERE d.member_id IN (:memberIds)
			ON CONFLICT (cause_key, device_id) DO NOTHING
			""", nativeQuery = true)
	int enqueue(@Param("causeKey") String causeKey, @Param("title") String title, @Param("body") String body,
			@Param("data") String data, @Param("memberIds") List<Long> memberIds, @Param("sendAfter") Instant sendAfter,
			@Param("now") Instant now);

	/** 보낼 시각이 된 알림을 잠근다. 다른 서버가 잠근 행은 건너뛴다. */
	@Query(value = """
			SELECT * FROM push_deliveries
			WHERE status = 'PENDING' AND send_after <= :now
			ORDER BY send_after, id
			LIMIT :limit
			FOR UPDATE SKIP LOCKED
			""", nativeQuery = true)
	List<PushDelivery> lockDue(@Param("now") Instant now, @Param("limit") int limit);

	/** 영수증(push receipt)을 확인할 차례인 알림. */
	@Query(value = """
			SELECT * FROM push_deliveries
			WHERE status = 'SENT' AND receipt_checked_at IS NULL AND receipt_check_after <= :now
			ORDER BY receipt_check_after, id
			LIMIT :limit
			FOR UPDATE SKIP LOCKED
			""", nativeQuery = true)
	List<PushDelivery> lockReceiptsDue(@Param("now") Instant now, @Param("limit") int limit);

	/** 아직 보내지 않은 알림 가운데 원인 키가 {@code causePrefix}로 시작하는 것을 지운다. */
	@Modifying
	@Query(value = "DELETE FROM push_deliveries WHERE status = 'PENDING' AND starts_with(cause_key, :causePrefix)",
			nativeQuery = true)
	int deletePendingByCausePrefix(@Param("causePrefix") String causePrefix);

	/** 끝난 지 오래된 알림을 지운다. 알림 문구에 가족의 이름이 들어 있다. */
	@Modifying
	@Query("DELETE FROM PushDelivery d WHERE d.status <> com.woorizip.notification.domain.PushDeliveryStatus.PENDING "
			+ "AND d.finishedAt <= :before")
	int deleteFinishedBefore(@Param("before") Instant before);

	/** 원인 키가 {@code causePrefix}로 시작하는 알림을 보낸 것까지 모두 지운다. */
	@Modifying
	@Query(value = "DELETE FROM push_deliveries WHERE starts_with(cause_key, :causePrefix)", nativeQuery = true)
	int deleteByCausePrefix(@Param("causePrefix") String causePrefix);

}
