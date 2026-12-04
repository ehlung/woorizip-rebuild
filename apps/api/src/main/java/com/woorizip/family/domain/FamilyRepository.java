package com.woorizip.family.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

	/** 가족 행을 잠그고 읽는다. 회원 탈퇴의 방장 넘기기와 가족 공간 삭제를 참여, 다른 구성원의 탈퇴와 하나씩 처리한다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT f FROM Family f WHERE f.id = :id")
	Optional<Family> lockById(@Param("id") long id);

	/** 마지막 구성원이 탈퇴하면 가족 행을 지운다. 가족을 가리키는 행을 모두 지운 뒤에 부른다. */
	@Modifying
	@Query("DELETE FROM Family f WHERE f.id = :id")
	int deleteFamily(@Param("id") long id);

}
