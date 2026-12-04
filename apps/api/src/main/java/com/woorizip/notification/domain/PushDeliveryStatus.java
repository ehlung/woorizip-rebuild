package com.woorizip.notification.domain;

/** 알림 발송 작업의 상태. */
public enum PushDeliveryStatus {

	/** 보낼 시각을 기다린다. */
	PENDING,

	/** Expo가 받았다. 15분 뒤 영수증(push receipt)을 확인한다. */
	SENT,

	/** 보내지 못하고 끝났다. */
	FAILED

}
