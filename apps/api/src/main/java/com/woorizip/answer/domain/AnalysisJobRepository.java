package com.woorizip.answer.domain;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AnalysisJobRepository extends JpaRepository<AnalysisJob, Long> {

	/** 답변의 작업, 만든 순서대로. */
	List<AnalysisJob> findByAnswerIdOrderByIdAsc(long answerId);

}
