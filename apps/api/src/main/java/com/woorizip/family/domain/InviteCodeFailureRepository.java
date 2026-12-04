package com.woorizip.family.domain;

import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InviteCodeFailureRepository extends JpaRepository<InviteCodeFailure, Long> {

	/** {@code since} 이후의 틀린 입력, 오래된 것부터. */
	List<InviteCodeFailure> findByUserIdAndCreatedAtAfterOrderByCreatedAtAsc(long userId, Instant since);

	/** 셀 필요가 없어진 오래된 기록을 지운다. */
	@Modifying
	@Query("DELETE FROM InviteCodeFailure f WHERE f.userId = :userId AND f.createdAt <= :before")
	int deleteOlderThan(@Param("userId") long userId, @Param("before") Instant before);

	/** 회원 탈퇴 때 사용자의 틀린 초대 코드 기록을 지운다. */
	@Modifying
	@Query("DELETE FROM InviteCodeFailure f WHERE f.userId = :userId")
	int deleteByUserId(@Param("userId") long userId);

}
