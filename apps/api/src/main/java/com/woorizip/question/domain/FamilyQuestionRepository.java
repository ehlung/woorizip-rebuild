package com.woorizip.question.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FamilyQuestionRepository extends JpaRepository<FamilyQuestion, Long> {

	/** 지금까지 배정한 마지막 주차. 아직 없으면 null이다. */
	@Query("SELECT MAX(fq.weekNumber) FROM FamilyQuestion fq WHERE fq.family.id = :familyId")
	Integer findLastWeek(@Param("familyId") long familyId);

	/** 이번 주 질문(가장 최근 주차). */
	@EntityGraph(attributePaths = "question")
	Optional<FamilyQuestion> findFirstByFamilyIdOrderByWeekNumberDesc(long familyId);

	/** 가족의 한 주차 질문. */
	@EntityGraph(attributePaths = "question")
	Optional<FamilyQuestion> findByFamilyIdAndWeekNumber(long familyId, int weekNumber);

	/** 지금까지 배정된 질문, 최근 주차부터. */
	@EntityGraph(attributePaths = "question")
	List<FamilyQuestion> findByFamilyIdOrderByWeekNumberDesc(long familyId);

	/** 가족 공간을 지울 때 배정한 질문을 모두 지운다. */
	@Modifying
	@Query("DELETE FROM FamilyQuestion fq WHERE fq.family.id = :familyId")
	int deleteByFamilyId(@Param("familyId") long familyId);

}
