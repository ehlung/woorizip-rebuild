package com.woorizip.answer.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnswerRepository extends JpaRepository<Answer, Long> {

	/** 이 구성원이 이 질문에 남긴 답변. 한 사람은 한 질문에 답변 하나다. */
	Optional<Answer> findByMemberIdAndFamilyQuestionId(long memberId, long familyQuestionId);

	boolean existsByMemberIdAndFamilyQuestionId(long memberId, long familyQuestionId);

	/**
	 * 한 주차 질문의 답변, 올린 순서대로. 작성자와 질문을 함께 읽어 답변 수와 관계없이 쿼리 한 번이다(A-53).
	 */
	@EntityGraph(attributePaths = { "member", "familyQuestion", "familyQuestion.question" })
	List<Answer> findByFamilyQuestionIdOrderByCreatedAtAscIdAsc(long familyQuestionId);

	/**
	 * 가족 안의 답변 하나. 다른 가족의 답변은 없는 답변과 똑같이 찾지 못한다(03-architecture 8장, A-34).
	 */
	@EntityGraph(attributePaths = { "member", "familyQuestion", "familyQuestion.question" })
	Optional<Answer> findByIdAndFamilyId(long id, long familyId);

	/** 가족 안의 답변 하나의 작성자와 질문. 엔티티를 읽지 않으므로, 잠금을 잡은 뒤에 답변을 처음 읽을 수 있다. */
	@Query("SELECT a.member.id AS memberId, a.familyQuestion.id AS familyQuestionId FROM Answer a "
			+ "WHERE a.id = :id AND a.family.id = :familyId")
	Optional<AnswerOwner> findOwner(@Param("id") long id, @Param("familyId") long familyId);

	interface AnswerOwner {

		long getMemberId();

		long getFamilyQuestionId();

	}

	/** 가족의 질문별 답변 수와 그중 이 구성원의 답변 수(보관함 R-01). */
	@Query("""
			SELECT a.familyQuestion.id AS familyQuestionId, COUNT(a) AS answerCount,
				SUM(CASE WHEN a.member.id = :memberId THEN 1 ELSE 0 END) AS myAnswerCount
			FROM Answer a
			WHERE a.family.id = :familyId
			GROUP BY a.familyQuestion.id
			""")
	List<QuestionAnswerCount> countByQuestion(@Param("familyId") long familyId, @Param("memberId") long memberId);

	interface QuestionAnswerCount {

		long getFamilyQuestionId();

		long getAnswerCount();

		long getMyAnswerCount();

	}

	/** 이 구성원의 답변 수(탈퇴 확인 화면 M-09). */
	long countByMemberId(long memberId);

	/** 이 구성원이 답변한 주차 질문, ID 순서대로. 탈퇴할 때 답변 잠금을 같은 순서로 잡는다. */
	@Query("SELECT a.familyQuestion.id FROM Answer a WHERE a.member.id = :memberId ORDER BY a.familyQuestion.id")
	List<Long> findQuestionIdsOfMember(@Param("memberId") long memberId);

	/** 이 구성원의 답변 ID와 지금 영상의 키. */
	@Query("SELECT a.id AS id, a.videoKey AS videoKey FROM Answer a WHERE a.member.id = :memberId")
	List<MemberAnswer> findVideosOfMember(@Param("memberId") long memberId);

	interface MemberAnswer {

		long getId();

		String getVideoKey();

	}

	/** 답변과 작업이 서로를 가리키므로, 작업을 지우기 전에 답변이 작업을 가리키지 않게 한다. */
	@Modifying
	@Query(value = "UPDATE answers SET current_job_id = NULL WHERE member_id = :memberId", nativeQuery = true)
	int detachJobsOfMember(@Param("memberId") long memberId);

	/** 회원 탈퇴 때 구성원의 답변을 모두 지운다. 답변을 가리키는 작업, 세션, 반응을 지운 뒤에 부른다. */
	@Modifying
	@Query("DELETE FROM Answer a WHERE a.member.id = :memberId")
	int deleteByMemberId(@Param("memberId") long memberId);

}
