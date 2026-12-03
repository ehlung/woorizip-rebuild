package com.woorizip.answer.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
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

}
