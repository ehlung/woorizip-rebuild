package com.woorizip.analysis.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnalysisJobRepository extends JpaRepository<AnalysisJob, Long> {

	/** 답변의 작업, 만든 순서대로. */
	List<AnalysisJob> findByAnswerIdOrderByIdAsc(long answerId);

	/** 답변을 지울 때 그 답변의 작업을 모두 지운다. 처리 중인 워커의 결과는 작업이 없어 받지 않는다. */
	@Modifying
	@Query("DELETE FROM AnalysisJob j WHERE j.answer.id = :answerId")
	int deleteByAnswerId(@Param("answerId") long answerId);

	/**
	 * 워커에 넘길 작업 하나를 잠근다. 다른 워커가 잠근 행은 건너뛴다(03-architecture 5장, PostgreSQL의 SKIP LOCKED).
	 */
	@Query(value = """
			SELECT * FROM analysis_jobs
			WHERE status = 'PENDING' AND run_after <= :now
			ORDER BY run_after, id
			LIMIT 1
			FOR UPDATE SKIP LOCKED
			""", nativeQuery = true)
	Optional<AnalysisJob> lockNextPending(@Param("now") Instant now);

	/** lease가 지난 작업 ID. 잠그지 않는다. 처리할 때 답변 잠금을 먼저 잡고 {@link #lockById(long)}로 다시 읽는다. */
	@Query("SELECT j.id FROM AnalysisJob j WHERE j.status = :status AND j.leaseUntil <= :now ORDER BY j.leaseUntil, j.id")
	List<Long> findLeaseExpired(@Param("status") AnalysisJobStatus status, @Param("now") Instant now, Limit limit);

	/** 작업 행을 잠그고 읽는다. 답변 잠금을 잡은 뒤에 부른다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT j FROM AnalysisJob j WHERE j.id = :id")
	Optional<AnalysisJob> lockById(@Param("id") long id);

	/** 작업의 답변을 쓴 구성원과 질문. 엔티티를 읽지 않으므로 잠금 이름을 만든 뒤 작업을 처음 읽을 수 있다. */
	@Query("SELECT j.answer.member.id AS memberId, j.answer.familyQuestion.id AS familyQuestionId "
			+ "FROM AnalysisJob j WHERE j.id = :id")
	Optional<JobOwner> findOwner(@Param("id") long id);

	interface JobOwner {

		long getMemberId();

		long getFamilyQuestionId();

	}

	/** 회원 탈퇴 때 구성원의 답변에 딸린 작업을 모두 지운다. 처리 중인 워커의 결과는 작업이 없어 받지 않는다. */
	@Modifying
	@Query(value = "DELETE FROM analysis_jobs WHERE answer_id IN (SELECT id FROM answers WHERE member_id = :memberId)",
			nativeQuery = true)
	int deleteOfMemberAnswers(@Param("memberId") long memberId);

}
