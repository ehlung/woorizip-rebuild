package com.woorizip.notification.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PushDeviceRepository extends JpaRepository<PushDevice, Long> {

	/**
	 * 기기를 이 구성원에게 등록한다. 다른 구성원에게 등록된 토큰이면 이 구성원에게 옮긴다. 같은 토큰이 동시에 와도 행은
	 * 하나다.
	 */
	@Modifying
	@Query(value = """
			INSERT INTO push_devices (member_id, token, registered_at) VALUES (:memberId, :token, :now)
			ON CONFLICT (token) DO UPDATE SET member_id = EXCLUDED.member_id, registered_at = EXCLUDED.registered_at
			""", nativeQuery = true)
	int register(@Param("memberId") long memberId, @Param("token") String token, @Param("now") Instant now);

	/** 이 구성원의 기기에서 토큰을 해제한다. 그 기기에 보낼 알림도 함께 지워진다(외래 키 ON DELETE CASCADE). */
	@Modifying
	@Query(value = "DELETE FROM push_devices WHERE member_id = :memberId AND token = :token", nativeQuery = true)
	int unregister(@Param("memberId") long memberId, @Param("token") String token);

	/** 한 사용자의 로그인을 모두 끊을 때 그 사용자의 기기를 모두 지운다. */
	@Modifying
	@Query(value = "DELETE FROM push_devices WHERE member_id IN (SELECT id FROM members WHERE user_id = :userId)",
			nativeQuery = true)
	int deleteAllOfUser(@Param("userId") long userId);

	/** 토큰이 무효라고 Expo가 알려 준 기기를 지운다. */
	@Modifying
	@Query(value = "DELETE FROM push_devices WHERE id IN (:ids)", nativeQuery = true)
	int deleteAllByIds(@Param("ids") Collection<Long> ids);

	List<PushDevice> findByMemberIdIn(Collection<Long> memberIds);

	/** 회원 탈퇴 때 구성원의 기기를 모두 지운다. 그 기기의 알림도 함께 지워진다(외래 키 ON DELETE CASCADE). */
	@Modifying
	@Query(value = "DELETE FROM push_devices WHERE member_id = :memberId", nativeQuery = true)
	int deleteByMemberId(@Param("memberId") long memberId);

}
