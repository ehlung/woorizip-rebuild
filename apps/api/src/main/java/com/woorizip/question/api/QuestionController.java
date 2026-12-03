package com.woorizip.question.api;

import java.util.List;

import com.woorizip.common.family.CurrentMember;
import com.woorizip.question.application.QuestionService;
import com.woorizip.question.application.QuestionService.ArchivedQuestion;
import com.woorizip.question.application.QuestionService.WeeklyQuestion;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 가족의 주차 질문. 가족 경로라 구성원 확인을 거친다(ADR 0008). */
@RestController
class QuestionController {

	private final QuestionService questions;

	QuestionController(QuestionService questions) {
		this.questions = questions;
	}

	/** 이번 주 질문(홈 H-01). */
	@GetMapping("/families/{familyId}/questions/current")
	WeeklyQuestion current(@PathVariable long familyId, @Parameter(hidden = true) CurrentMember member) {
		return this.questions.current(member.familyId());
	}

	/** 지금까지 배정된 질문, 최근 주차부터. 질문별 답변 수와 내 답변 여부를 함께 준다(보관함 R-01). */
	@GetMapping("/families/{familyId}/questions")
	List<ArchivedQuestion> all(@PathVariable long familyId, @Parameter(hidden = true) CurrentMember member) {
		return this.questions.all(member.familyId(), member.memberId());
	}

}
