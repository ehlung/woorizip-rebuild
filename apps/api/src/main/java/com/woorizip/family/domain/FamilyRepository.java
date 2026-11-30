package com.woorizip.family.domain;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface FamilyRepository extends JpaRepository<Family, Long> {

	boolean existsByInviteCode(String inviteCode);

	Optional<Family> findByInviteCode(String inviteCode);

	/** 참여할 때 가족 행을 잠가, 동시에 들어와도 인원 제한(20명)을 함께 넘지 않게 한다(03-architecture 8장). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Family> findWithLockByInviteCode(String inviteCode);

}
