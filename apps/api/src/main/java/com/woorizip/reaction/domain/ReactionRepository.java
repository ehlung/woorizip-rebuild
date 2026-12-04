package com.woorizip.reaction.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReactionRepository extends JpaRepository<Reaction, Long> {

	boolean existsByAnswerIdAndMemberIdAndType(long answerId, long memberId, ReactionType type);

	@Modifying
	@Query("DELETE FROM Reaction r WHERE r.answer.id = :answerId AND r.member.id = :memberId AND r.type = :type")
	int deleteOne(@Param("answerId") long answerId, @Param("memberId") long memberId,
			@Param("type") ReactionType type);

	/** 답변을 지우거나 다시 찍기를 마칠 때 그 답변의 반응을 모두 지운다. */
	@Modifying
	@Query("DELETE FROM Reaction r WHERE r.answer.id = :answerId")
	int deleteByAnswerId(@Param("answerId") long answerId);

	/** 답변의 반응과 누른 구성원, 누른 순서대로. 쿼리 한 번이다. */
	@Query("SELECT r FROM Reaction r JOIN FETCH r.member WHERE r.answer.id = :answerId ORDER BY r.createdAt, r.id")
	List<Reaction> findWithMembers(@Param("answerId") long answerId);

	/** 한 주차 질문의 답변별 반응 수. 반응이 없는 답변은 빠진다. 답변 수와 관계없이 쿼리 한 번이다(A-53). */
	@Query("""
			SELECT r.answer.id AS answerId, COUNT(r) AS reactionCount
			FROM Reaction r
			WHERE r.answer.familyQuestion.id = :familyQuestionId
			GROUP BY r.answer.id
			""")
	List<AnswerReactionCount> countByAnswer(@Param("familyQuestionId") long familyQuestionId);

	interface AnswerReactionCount {

		long getAnswerId();

		long getReactionCount();

	}

	/** 회원 탈퇴 때 구성원이 남긴 반응과 구성원의 답변에 달린 반응을 모두 지운다. */
	@Modifying
	@Query(value = """
			DELETE FROM reactions
			WHERE member_id = :memberId OR answer_id IN (SELECT id FROM answers WHERE member_id = :memberId)
			""", nativeQuery = true)
	int deleteOfMember(@Param("memberId") long memberId);

}
