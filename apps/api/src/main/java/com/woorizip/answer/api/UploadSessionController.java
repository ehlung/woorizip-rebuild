package com.woorizip.answer.api;

import java.util.UUID;

import com.woorizip.answer.application.UploadService;
import com.woorizip.answer.application.UploadService.CompletedUpload;
import com.woorizip.answer.application.UploadService.IssuedSession;
import com.woorizip.common.family.CurrentMember;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 영상 답변 업로드 (ADR 0003, docs/plans/answers.md "PR 1: 업로드"). 가족 경로라 구성원 확인을 거친다(ADR 0008).
 * 앱은 세션을 받아 S3에 직접 올리고, 다 올리면 완료를 알린다.
 */
@RestController
class UploadSessionController {

	private final UploadService uploads;

	UploadSessionController(UploadService uploads) {
		this.uploads = uploads;
	}

	/**
	 * 이번 주 질문에 올릴 업로드 세션. 그 질문에 내 답변이 있으면 다시 찍기이고, 한국 시간 하루에 20번까지다. 업로드 주소는
	 * 15분 동안 쓸 수 있고, 완료 알림은 발급 후 1일까지 받는다.
	 */
	@PostMapping("/families/{familyId}/upload-sessions")
	@ResponseStatus(HttpStatus.CREATED)
	IssuedSession issue(@PathVariable long familyId, @Parameter(hidden = true) CurrentMember member,
			@Valid @RequestBody IssueRequest request) {
		return this.uploads.issue(member, request.weekNumber());
	}

	/**
	 * 업로드를 다 했다는 알림. 서버가 파일을 확인한 뒤 답변을 분석 중으로 저장하거나, 다시 찍기면 영상을 바꾼다. 응답을 받지
	 * 못했으면 같은 세션으로 다시 보내도 답변은 하나만 생긴다. 앱은 이 응답을 받은 뒤에 기기의 녹화본을 지운다.
	 */
	@PostMapping("/families/{familyId}/upload-sessions/{sessionId}/complete")
	CompletedUpload complete(@PathVariable long familyId, @PathVariable UUID sessionId,
			@Parameter(hidden = true) CurrentMember member) {
		return this.uploads.complete(member, sessionId);
	}

	/** @param weekNumber 앱이 보고 있던 이번 주 질문의 주차 */
	record IssueRequest(@NotNull @Positive Integer weekNumber) {
	}

}
