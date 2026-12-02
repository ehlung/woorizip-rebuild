package com.woorizip.answer.domain;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AnswerRepository extends JpaRepository<Answer, Long> {

	/** 이 구성원이 이 질문에 남긴 답변. 한 사람은 한 질문에 답변 하나다. */
	Optional<Answer> findByMemberIdAndFamilyQuestionId(long memberId, long familyQuestionId);

	boolean existsByMemberIdAndFamilyQuestionId(long memberId, long familyQuestionId);

}
