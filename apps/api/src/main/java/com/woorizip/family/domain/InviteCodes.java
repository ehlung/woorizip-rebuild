package com.woorizip.family.domain;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 초대 코드를 만든다. 헷갈리는 글자(0, O, 1, I, L)를 뺀 대문자와 숫자 31가지로 8자리다(user-flows 2장, V1의
 * {@code families.invite_code} 제약).
 */
public final class InviteCodes {

	static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

	static final int LENGTH = 8;

	private static final SecureRandom RANDOM = new SecureRandom();

	private static final Pattern FORMAT = Pattern.compile("^[A-HJKMNP-Z2-9]{8}$");

	private static final Pattern IGNORED = Pattern.compile("[\\s-]");

	private InviteCodes() {
	}

	public static String newCode() {
		StringBuilder code = new StringBuilder(LENGTH);
		for (int i = 0; i < LENGTH; i++) {
			code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
		}
		return code.toString();
	}

	/**
	 * 사용자가 넣은 코드를 비교할 모양으로 바꾼다. 공백과 {@code -}를 지우고 대문자로 바꾼다. 그래도 초대 코드 모양이
	 * 아니면(헷갈리는 글자가 들어 있는 등) 비어 있다.
	 */
	public static Optional<String> normalize(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		String code = IGNORED.matcher(raw).replaceAll("").toUpperCase(Locale.ROOT);
		return FORMAT.matcher(code).matches() ? Optional.of(code) : Optional.empty();
	}

}
