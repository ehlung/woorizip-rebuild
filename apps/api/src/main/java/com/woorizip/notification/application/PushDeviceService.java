package com.woorizip.notification.application;

import java.time.Clock;
import java.util.List;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ApiProblem;
import com.woorizip.common.family.CurrentMember;
import com.woorizip.notification.domain.PushDeviceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 알림을 받을 기기를 등록하고 해제한다 (03-architecture 7장, docs/plans/push.md "PR 1"). 앱은 가족 연결을 마친 뒤 알림
 * 권한을 받으면 등록하고, 로그아웃할 때 해제한다.
 */
@Service
public class PushDeviceService {

	static final int TOKEN_MAX_LENGTH = 255;

	private final PushDeviceRepository devices;

	private final Clock clock;

	PushDeviceService(PushDeviceRepository devices, Clock clock) {
		this.devices = devices;
		this.clock = clock;
	}

	/** 이 기기를 내 기기로 등록한다. 다른 구성원에게 등록된 토큰이면 내 기기로 옮긴다. */
	@Transactional
	public void register(CurrentMember member, String token) {
		this.devices.register(member.memberId(), validated(token), this.clock.instant());
	}

	/** 내 기기에서 토큰을 해제한다. 없어도 성공이다. */
	@Transactional
	public void unregister(CurrentMember member, String token) {
		this.devices.unregister(member.memberId(), validated(token));
	}

	private static String validated(String token) {
		String stripped = (token != null) ? token.strip() : "";
		if (stripped.isEmpty() || stripped.length() > TOKEN_MAX_LENGTH) {
			throw ApiException.validationFailed(List.of(new ApiProblem.FieldError("token",
					"기기 토큰은 1자 이상 " + TOKEN_MAX_LENGTH + "자 이하여야 합니다.")));
		}
		return stripped;
	}

}
