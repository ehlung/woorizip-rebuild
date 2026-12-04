package com.woorizip.user.api;

import com.woorizip.common.security.CurrentUser;
import com.woorizip.user.application.AccountDeletionService;
import com.woorizip.user.application.AccountDeletionService.DeletionPreview;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 회원 탈퇴. 가족 경로 밖의 API다(03-architecture 8장, docs/plans/account-deletion.md). */
@RestController
@RequestMapping("/me/account-deletion")
class AccountDeletionController {

	private final AccountDeletionService deletions;

	AccountDeletionController(AccountDeletionService deletions) {
		this.deletions = deletions;
	}

	/** 탈퇴 확인 화면(M-09)에 보여 줄 것: 지워질 내 답변 수, 방장이면 넘겨받을 구성원의 별명, 가족 공간도 지워지는지. */
	@GetMapping
	DeletionPreview previewAccountDeletion(@Parameter(hidden = true) CurrentUser user) {
		return this.deletions.preview(user.id());
	}

	/**
	 * 비밀번호를 다시 확인하고 계정과 내 답변, 반응, 기기를 모두 지운다. 비밀번호가 틀리면 400
	 * {@code PASSWORD_INCORRECT}이고, 로그인과 같이 여러 번 틀리면 429 {@code LOGIN_LOCKED}다. 지운 뒤 남은 토큰으로
	 * 요청하면 401이다.
	 */
	@PostMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteAccount(@Parameter(hidden = true) CurrentUser user, @Valid @RequestBody DeleteAccountRequest request) {
		this.deletions.delete(user.id(), request.password());
	}

	record DeleteAccountRequest(@NotNull String password) {
	}

}
