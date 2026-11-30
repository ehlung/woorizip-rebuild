package com.woorizip.family.api;

import com.woorizip.common.security.CurrentUser;
import com.woorizip.family.application.FamilyInviteService;
import com.woorizip.family.application.FamilyInviteService.InvitePreview;
import com.woorizip.family.application.FamilyService.FamilyInfo;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 초대 코드로 가족 확인과 참여. 아직 가족이 없는 사용자가 쓰므로 가족 경로 밖이다(03-architecture 8장). 코드는 접근 로그에
 * 남지 않도록 경로가 아니라 요청 본문으로 받는다.
 */
@RestController
@RequestMapping("/family-invites")
class FamilyInviteController {

	private final FamilyInviteService invites;

	FamilyInviteController(FamilyInviteService invites) {
		this.invites = invites;
	}

	/** 초대 코드로 들어갈 가족의 이름, 방장 이름, 구성원 수를 본다. */
	@PostMapping("/lookup")
	InvitePreview lookup(@Parameter(hidden = true) CurrentUser user, @Valid @RequestBody LookupRequest request) {
		return this.invites.lookup(user.id(), request.inviteCode());
	}

	/** 초대 코드로 가족에 들어간다. */
	@PostMapping("/accept")
	@ResponseStatus(HttpStatus.CREATED)
	FamilyInfo accept(@Parameter(hidden = true) CurrentUser user, @Valid @RequestBody AcceptRequest request) {
		return this.invites.accept(user.id(), request.inviteCode(), request.relation());
	}

	record LookupRequest(@NotBlank @Size(max = 20) String inviteCode) {
	}

	record AcceptRequest(@NotBlank @Size(max = 20) String inviteCode, @NotBlank @Size(max = 20) String relation) {
	}

}
