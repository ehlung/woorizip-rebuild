package com.woorizip.answer.api;

import java.util.List;

import com.woorizip.answer.application.AnswerService;
import com.woorizip.answer.application.AnswerService.AnswerCard;
import com.woorizip.answer.application.AnswerService.AnswerDetail;
import com.woorizip.common.family.CurrentMember;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 답변 보기, 고치기, 지우기 (docs/plans/answers.md "PR 2", "PR 2-2"). 가족 경로라 구성원 확인을 거친다(ADR 0008).
 */
@RestController
class AnswerController {

	private final AnswerService answers;

	AnswerController(AnswerService answers) {
		this.answers = answers;
	}

	/**
	 * 그 주차 질문의 가족 답변, 올린 순서대로(홈 H-01, 보관함 R-02). 분석 중인 답변이 있으면 앱이 이 목록을 다시
	 * 불러 상태를 확인한다.
	 */
	@GetMapping("/families/{familyId}/questions/{weekNumber}/answers")
	List<AnswerCard> week(@PathVariable long familyId, @PathVariable int weekNumber,
			@Parameter(hidden = true) CurrentMember member) {
		return this.answers.week(member, weekNumber);
	}

	/** 답변 상세(H-04). 재생 주소와 썸네일 주소는 1시간 동안 쓸 수 있다. */
	@GetMapping("/families/{familyId}/answers/{answerId}")
	AnswerDetail detail(@PathVariable long familyId, @PathVariable long answerId,
			@Parameter(hidden = true) CurrentMember member) {
		return this.answers.detail(member, answerId);
	}

	/** 작성자가 제목과 요약을 고친다. 보낸 항목만 고치고, 요약을 빈 글자로 보내면 비운다. */
	@PatchMapping("/families/{familyId}/answers/{answerId}")
	AnswerDetail edit(@PathVariable long familyId, @PathVariable long answerId,
			@Parameter(hidden = true) CurrentMember member, @Valid @RequestBody EditRequest request) {
		return this.answers.edit(member, answerId, request.title(), request.summary());
	}

	/** 작성자가 답변을 지운다. 영상 파일은 응답 뒤 삭제 작업이 지운다. */
	@DeleteMapping("/families/{familyId}/answers/{answerId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteAnswer(@PathVariable long familyId, @PathVariable long answerId,
			@Parameter(hidden = true) CurrentMember member) {
		this.answers.delete(member, answerId);
	}

	record EditRequest(@Size(max = 100) String title, @Size(max = 2000) String summary) {
	}

}
