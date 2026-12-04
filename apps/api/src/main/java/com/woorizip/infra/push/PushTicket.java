package com.woorizip.infra.push;

/**
 * 알림 하나를 보내면 Expo가 바로 돌려주는 티켓(push ticket) (Expo 문서 "Push tickets"). Expo가 받았다는 뜻이지 기기에
 * 닿았다는 뜻은 아니다. 그 결과는 나중에 영수증(push receipt)으로 확인한다.
 * @param id 받았을 때의 영수증 ID. 15분 뒤 이 ID로 영수증을 확인한다
 * @param error 받지 못했을 때의 오류 코드(예: {@code DeviceNotRegistered})
 */
public record PushTicket(String id, String error, String message) {

	/** 기기 토큰이 더는 유효하지 않다는 오류. 그 토큰으로 다시 보내지 않는다. */
	public static final String DEVICE_NOT_REGISTERED = "DeviceNotRegistered";

	public static PushTicket accepted(String id) {
		return new PushTicket(id, null, null);
	}

	public static PushTicket rejected(String error, String message) {
		return new PushTicket(null, error, message);
	}

	public boolean ok() {
		return this.error == null;
	}

	public boolean deviceNotRegistered() {
		return DEVICE_NOT_REGISTERED.equals(this.error);
	}

}
