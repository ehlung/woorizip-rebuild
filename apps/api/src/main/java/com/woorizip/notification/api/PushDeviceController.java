package com.woorizip.notification.api;

import com.woorizip.common.family.CurrentMember;
import com.woorizip.notification.application.PushDeviceService;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 알림을 받을 기기 등록과 해제 (docs/plans/push.md "PR 1"). 가족 경로라 구성원 확인을 거친다(ADR 0008).
 */
@RestController
class PushDeviceController {

	private final PushDeviceService devices;

	PushDeviceController(PushDeviceService devices) {
		this.devices = devices;
	}

	/** 이 기기의 Expo 푸시 토큰을 내 기기로 등록한다. 앱은 가족 연결 뒤 알림 권한을 받으면 부른다. */
	@PostMapping("/families/{familyId}/push-devices")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void registerPushDevice(@PathVariable long familyId, @Parameter(hidden = true) CurrentMember member,
			@RequestBody RegisterRequest request) {
		this.devices.register(member, request.token());
	}

	/** 내 기기에서 토큰을 해제한다. 앱은 로그아웃할 때 부른다. 없어도 성공이다. */
	@DeleteMapping("/families/{familyId}/push-devices")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void unregisterPushDevice(@PathVariable long familyId, @Parameter(hidden = true) CurrentMember member,
			@RequestParam String token) {
		this.devices.unregister(member, token);
	}

	/** @param token 기기의 Expo 푸시 토큰 */
	record RegisterRequest(String token) {
	}

}
