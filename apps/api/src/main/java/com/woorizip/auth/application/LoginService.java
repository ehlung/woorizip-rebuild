package com.woorizip.auth.application;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import com.woorizip.auth.domain.Emails;
import com.woorizip.auth.domain.IdentityProvider;
import com.woorizip.auth.domain.LoginFailure;
import com.woorizip.auth.domain.LoginFailureRepository;
import com.woorizip.auth.domain.UserIdentity;
import com.woorizip.auth.domain.UserIdentityRepository;
import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.infra.db.AdvisoryLocks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 이메일 로그인 (ADR 0009, 03-architecture 8장).
 *
 * <p>이메일이 없을 때와 비밀번호가 틀렸을 때 같은 응답을 준다(A-47). 응답 시간도 맞추려고, 이메일이 없으면 가짜 해시로
 * 비밀번호를 한 번 비교한다(Spring Security {@code DaoAuthenticationProvider}와 같은 방식). 연속 실패 횟수도 가입
 * 여부와 관계없이 이메일로 센다. 잠금과 재설정 요구도 같은 이유로 가입 여부와 관계없이 같은 응답을 준다.
 */
@Service
public class LoginService {

	private static final Logger log = LoggerFactory.getLogger(LoginService.class);

	private static final String USER_NOT_FOUND_PASSWORD = "userNotFoundPassword";

	private final UserIdentityRepository identities;

	private final LoginFailureRepository failures;

	private final PasswordEncoder passwordEncoder;

	private final SessionTokens sessions;

	private final AdvisoryLocks locks;

	private final Clock clock;

	private volatile String userNotFoundHash;

	LoginService(UserIdentityRepository identities, LoginFailureRepository failures, PasswordEncoder passwordEncoder,
			SessionTokens sessions, AdvisoryLocks locks, Clock clock) {
		this.identities = identities;
		this.failures = failures;
		this.passwordEncoder = passwordEncoder;
		this.sessions = sessions;
		this.locks = locks;
		this.clock = clock;
	}

	/** 실패 횟수는 실패 응답을 보내도 남아야 하므로 이 예외로는 롤백하지 않는다. */
	@Transactional(noRollbackFor = ApiException.class)
	public SessionTokens.Tokens login(String rawEmail, String password) {
		String email = Emails.normalize(rawEmail);
		Optional<UserIdentity> identity = this.identities.findByProviderAndSubject(IdentityProvider.EMAIL, email);
		checkPassword(email, identity, password, ErrorCode.LOGIN_FAILED);
		return this.sessions.startSession(identity.get().getUser());
	}

	/**
	 * 로그인한 사용자의 비밀번호를 다시 확인한다(회원 탈퇴, docs/plans/account-deletion.md). 남은 access token을 가진
	 * 사람이 비밀번호를 끝없이 맞혀 볼 수 없게, 틀린 횟수는 로그인과 같은 이메일 연속 실패 횟수에 더하고 잠금도 같이
	 * 받는다. 틀리면 400 {@code PASSWORD_INCORRECT}다. 401은 앱이 토큰 만료로 처리하므로 쓰지 않는다.
	 *
	 * <p>0단계의 로그인 수단은 이메일뿐이다. 계정이 없으면(이미 탈퇴함) 401이다. 1단계의 소셜 로그인 사용자는
	 * 비밀번호가 없으므로 확인 방법을 그때 정한다.
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public void confirmPassword(long userId, String password) {
		UserIdentity identity = this.identities.findByUserIdAndProvider(userId, IdentityProvider.EMAIL)
			.orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
		checkPassword(identity.getSubject(), Optional.of(identity), password, ErrorCode.PASSWORD_INCORRECT);
	}

	/**
	 * 잠금과 재설정 요구를 먼저 보고 비밀번호를 비교한다. 틀리면 실패 횟수를 더하고 {@code mismatch}로 거부하고, 맞으면
	 * 실패 기록을 지운다.
	 */
	private void checkPassword(String email, Optional<UserIdentity> identity, String password, ErrorCode mismatch) {
		// 같은 이메일로 동시에 시도해도 실패 횟수와 잠금이 빠지지 않게 한 번에 하나씩 처리한다.
		this.locks.lockForTransaction("login-email:" + email);
		Instant now = this.clock.instant();
		Optional<LoginFailure> failure = this.failures.findById(email);
		if (failure.isPresent() && failure.get().requiresPasswordReset()) {
			throw new ApiException(ErrorCode.PASSWORD_RESET_REQUIRED);
		}
		if (failure.isPresent() && failure.get().isLocked(now)) {
			throw ApiException.retryAfter(ErrorCode.LOGIN_LOCKED, failure.get().remainingLock(now));
		}
		if (!passwordMatches(identity, password)) {
			LoginFailure record = failure.orElseGet(() -> new LoginFailure(email));
			record.recordFailure(now);
			this.failures.save(record);
			logLock(record, now);
			throw new ApiException(mismatch);
		}
		failure.ifPresent(this.failures::delete);
	}

	/** 잠금이 얼마나 자주 걸리는지 보려고 남긴다(OWASP 인증 치트시트). 이메일은 개인정보라 남기지 않는다. */
	private static void logLock(LoginFailure record, Instant now) {
		if (record.requiresPasswordReset()) {
			log.warn("로그인 잠금: 연속 {}번 실패해 비밀번호 재설정이 필요함", record.getConsecutiveFailures());
		}
		else if (record.isLocked(now)) {
			log.info("로그인 잠금: 연속 {}번 실패, {}초", record.getConsecutiveFailures(),
					record.remainingLock(now).toSeconds());
		}
	}

	private boolean passwordMatches(Optional<UserIdentity> identity, String password) {
		// 가입 때 72바이트를 넘는 비밀번호는 받지 않았다. BCrypt가 예외를 던지기 전에 실패로 처리한다.
		if (password.getBytes(StandardCharsets.UTF_8).length > PasswordPolicy.MAX_BYTES) {
			return false;
		}
		if (identity.isEmpty()) {
			this.passwordEncoder.matches(password, userNotFoundHash());
			return false;
		}
		return this.passwordEncoder.matches(password, identity.get().getPasswordHash());
	}

	private String userNotFoundHash() {
		if (this.userNotFoundHash == null) {
			this.userNotFoundHash = this.passwordEncoder.encode(USER_NOT_FOUND_PASSWORD);
		}
		return this.userNotFoundHash;
	}

}
