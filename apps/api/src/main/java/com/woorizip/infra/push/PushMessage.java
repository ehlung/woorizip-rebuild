package com.woorizip.infra.push;

import java.util.Map;

/**
 * Expo 푸시 서비스에 보낼 알림 하나 (Expo 문서 "Message request format").
 * @param to 받을 기기의 Expo 푸시 토큰
 * @param data 알림을 눌렀을 때 앱이 열 화면과 가족 ID 같은 값(03-architecture 7장). 4KiB까지다
 */
public record PushMessage(String to, String title, String body, Map<String, String> data) {
}
