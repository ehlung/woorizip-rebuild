package com.woorizip.user.application;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.user.domain.ScreenSize;
import com.woorizip.user.domain.User;
import com.woorizip.user.domain.UserRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 계정 조회. 앱은 로그인한 뒤 이것으로 가족이 있는지 보고 홈과 가족 연결 화면 중 어디로 갈지 정한다
 * (user-flows A, docs/plans/family.md).
 */
@Service
public class MyAccountService {

	private final UserRepository users;

	private final MemberRepository members;

	MyAccountService(UserRepository users, MemberRepository members) {
		this.users = users;
		this.members = members;
	}

	@Transactional(readOnly = true)
	public MyAccount get(long userId) {
		User user = this.users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
		MyFamily family = this.members.findActiveWithFamilyByUser(userId)
			.map(member -> new MyFamily(member.getFamily().getId(), member.getFamily().getName()))
			.orElse(null);
		return new MyAccount(user.getId(), user.getNickname(), user.getScreenSize(), family);
	}

	/** {@code family}는 아직 가족에 속하지 않았으면 null이다. */
	public record MyAccount(long userId, String nickname, ScreenSize screenSize, @Nullable MyFamily family) {
	}

	public record MyFamily(long familyId, String name) {
	}

}
