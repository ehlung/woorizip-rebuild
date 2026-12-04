package com.woorizip.infra.push;

/**
 * 보낸 알림을 Apple과 Google 쪽에 넘긴 결과를 나중에 확인하는 영수증(push receipt) (Expo 문서 "Push receipts").
 * @param error 실패했을 때의 오류 코드(예: {@code DeviceNotRegistered})
 */
public record PushReceipt(String error, String message) {

	public boolean deviceNotRegistered() {
		return PushTicket.DEVICE_NOT_REGISTERED.equals(this.error);
	}

}
