package com.woorizip.answer.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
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

}
