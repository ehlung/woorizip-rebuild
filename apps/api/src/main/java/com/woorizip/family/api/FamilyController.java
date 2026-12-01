package com.woorizip.family.api;

import java.util.List;

import com.woorizip.common.family.CurrentMember;
import com.woorizip.common.security.CurrentUser;
import com.woorizip.family.application.FamilyService;
import com.woorizip.family.application.FamilyService.FamilyInfo;
import com.woorizip.family.application.FamilyService.MemberInfo;
import com.woorizip.question.domain.FirstQuestionWeek;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 가족 만들기와 가족 조회. 가족 만들기는 가족 경로 밖이고, 조회는 가족 경로 아래라 구성원 확인을 거친다(ADR 0008).
 */
@RestController
class FamilyController {

	private final FamilyService families;

	FamilyController(FamilyService families) {
		this.families = families;
	}

	/** 가족을 만든다. 만든 사람이 방장이 되고, 가족마다 초대 코드가 하나 생긴다. */
	@PostMapping("/families")
	@ResponseStatus(HttpStatus.CREATED)
	FamilyInfo create(@Parameter(hidden = true) CurrentUser user, @Valid @RequestBody CreateFamilyRequest request) {
		return this.families.create(user.id(), request.name(), request.relation(), request.firstQuestionWeek());
	}

	/** 가족 이름, 초대 코드, 만든 날. */
	@GetMapping("/families/{familyId}")
	FamilyInfo get(@PathVariable long familyId, @Parameter(hidden = true) CurrentMember member) {
		return this.families.get(member.familyId());
	}

	/** 활성 구성원 목록, 들어온 순서대로. */
	@GetMapping("/families/{familyId}/members")
	List<MemberInfo> members(@PathVariable long familyId, @Parameter(hidden = true) CurrentMember member) {
		return this.families.members(member.familyId());
	}

	/**
	 * 호칭은 앱이 목록(엄마, 아빠 등)과 직접 입력을 보여 주고, 서버는 글자로 받는다. {@code firstQuestionWeek}는 수요일
	 * 0시부터 월요일 오전 6시 전(한국 시간)에 만들 때 앱이 방장에게 묻는 값이고, 비어 있으면 다음 월요일이다. 그 밖의
	 * 시각에는 무시한다.
	 */
	record CreateFamilyRequest(@NotBlank @Size(max = 20) String name, @NotBlank @Size(max = 20) String relation,
			FirstQuestionWeek firstQuestionWeek) {
	}

}
