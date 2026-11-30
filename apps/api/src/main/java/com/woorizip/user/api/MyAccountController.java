package com.woorizip.user.api;

import com.woorizip.common.security.CurrentUser;
import com.woorizip.user.application.MyAccountService;
import com.woorizip.user.application.MyAccountService.MyAccount;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 내 계정. 가족 경로 밖의 API다(03-architecture 8장). */
@RestController
class MyAccountController {

	private final MyAccountService accounts;

	MyAccountController(MyAccountService accounts) {
		this.accounts = accounts;
	}

	/** 내 이름, 화면 크기, 지금 속한 가족. 가족이 없으면 family가 null이다. */
	@GetMapping("/me")
	MyAccount me(@Parameter(hidden = true) CurrentUser user) {
		return this.accounts.get(user.id());
	}

}
