package com.woorizip.family.domain;

import java.security.SecureRandom;

/**
 * 초대 코드를 만든다. 헷갈리는 글자(0, O, 1, I, L)를 뺀 대문자와 숫자 31가지로 8자리다(user-flows 2장, V1의
 * {@code families.invite_code} 제약).
 */
public final class InviteCodes {

	static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

	static final int LENGTH = 8;

	private static final SecureRandom RANDOM = new SecureRandom();

	private InviteCodes() {
	}

	public static String newCode() {
		StringBuilder code = new StringBuilder(LENGTH);
		for (int i = 0; i < LENGTH; i++) {
			code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
		}
		return code.toString();
	}

}
