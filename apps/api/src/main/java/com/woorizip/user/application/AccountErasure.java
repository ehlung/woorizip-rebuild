package com.woorizip.user.application;

import java.util.Optional;

import com.woorizip.auth.domain.EmailCodeRepository;
import com.woorizip.auth.domain.IdentityProvider;
import com.woorizip.auth.domain.LoginFailureRepository;
import com.woorizip.auth.domain.PasswordResetTicketRepository;
import com.woorizip.auth.domain.RefreshTokenRepository;
import com.woorizip.auth.domain.SignupTicketRepository;
import com.woorizip.auth.domain.UserIdentity;
import com.woorizip.auth.domain.UserIdentityRepository;
import com.woorizip.family.domain.InviteCodeFailureRepository;
import com.woorizip.infra.mail.MailJobRepository;
import com.woorizip.user.domain.User;
import com.woorizip.user.domain.UserConsentRepository;
import com.woorizip.user.domain.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴하는 사용자의 계정 쪽 행을 지운다(03-architecture 9장, docs/plans/account-deletion.md). 이메일로 남은 기록(인증
 * 코드, 가입·재설정 확인 값, 메일 발송 기록, 로그인 실패 기록)도 지운다. 이 표들은 따로 정리하는 작업이 없어, 지우지
 * 않으면 이메일 주소가 계속 남는다.
 */
@Component
class AccountErasure {

	private final UserRepository users;

	private final UserIdentityRepository identities;

	private final UserConsentRepository consents;

	private final RefreshTokenRepository refreshTokens;

	private final InviteCodeFailureRepository inviteCodeFailures;

	private final EmailCodeRepository emailCodes;

	private final SignupTicketRepository signupTickets;

	private final PasswordResetTicketRepository passwordResetTickets;

	private final MailJobRepository mails;

	private final LoginFailureRepository loginFailures;

	AccountErasure(UserRepository users, UserIdentityRepository identities, UserConsentRepository consents,
			RefreshTokenRepository refreshTokens, InviteCodeFailureRepository inviteCodeFailures,
			EmailCodeRepository emailCodes, SignupTicketRepository signupTickets,
			PasswordResetTicketRepository passwordResetTickets, MailJobRepository mails,
			LoginFailureRepository loginFailures) {
		this.users = users;
		this.identities = identities;
		this.consents = consents;
		this.refreshTokens = refreshTokens;
		this.inviteCodeFailures = inviteCodeFailures;
		this.emailCodes = emailCodes;
		this.signupTickets = signupTickets;
		this.passwordResetTickets = passwordResetTickets;
		this.mails = mails;
		this.loginFailures = loginFailures;
	}

	/** 계정을 가리키는 행을 모두 지운 뒤 계정 행을 지운다. 가족 쪽 데이터는 먼저 지운 뒤에 부른다. */
	@Transactional(propagation = Propagation.MANDATORY)
	void erase(User user) {
		long userId = user.getId();
		Optional<String> email = this.identities.findByUserIdAndProvider(userId, IdentityProvider.EMAIL)
			.map(UserIdentity::getSubject);
		this.refreshTokens.deleteByUserId(userId);
		this.identities.deleteByUserId(userId);
		this.consents.deleteByUserId(userId);
		this.inviteCodeFailures.deleteByUserId(userId);
		email.ifPresent(address -> {
			this.emailCodes.deleteByEmail(address);
			this.signupTickets.deleteByEmail(address);
			this.passwordResetTickets.deleteByEmail(address);
			this.mails.deleteByRecipient(address);
			this.loginFailures.deleteByEmail(address);
		});
		this.users.deleteUser(userId);
	}

}
