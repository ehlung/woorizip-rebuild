package com.woorizip.user.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserConsentRepository extends JpaRepository<UserConsent, Long> {

	List<UserConsent> findByUserId(Long userId);

	/** 회원 탈퇴 때 동의 기록을 지운다. */
	@Modifying
	@Query("DELETE FROM UserConsent c WHERE c.user.id = :userId")
	int deleteByUserId(@Param("userId") long userId);

}
