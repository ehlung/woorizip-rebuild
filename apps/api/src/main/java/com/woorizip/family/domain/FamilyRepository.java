package com.woorizip.family.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FamilyRepository extends JpaRepository<Family, Long> {

	boolean existsByInviteCode(String inviteCode);

	Optional<Family> findByInviteCode(String inviteCode);

	/** 참여할 때 가족 행을 잠가, 동시에 들어와도 인원 제한(20명)을 함께 넘지 않게 한다(03-architecture 8장). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Family> findWithLockByInviteCode(String inviteCode);

	/**
	 * 질문을 배정할 차례인 가족을 잠가서 가져온다. 서버가 여러 대여도 같은 가족을 두 번 잡지 않도록 다른 서버가 잡은
	 * 행은 건너뛴다(03-architecture 7장).
	 */
	@Query(value = """
			SELECT * FROM families
			WHERE next_question_at <= :now
			ORDER BY next_question_at
			LIMIT :limit
			FOR UPDATE SKIP LOCKED""", nativeQuery = true)
	List<Family> lockDueForQuestion(@Param("now") Instant now, @Param("limit") int limit);

}
