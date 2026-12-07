package com.woorizip.family.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.family.application.FamilyService.FamilyInfo;
import com.woorizip.family.domain.Family;
import com.woorizip.family.domain.FamilyRepository;
import com.woorizip.family.domain.InviteCodeFailure;
import com.woorizip.family.domain.InviteCodeFailureRepository;
import com.woorizip.family.domain.InviteCodes;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.family.domain.MemberRole;
import com.woorizip.family.domain.MemberStatus;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.user.domain.User;
import com.woorizip.user.domain.UserRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 초대 코드로 가족 확인과 참여 (user-flows A, docs/plans/family.md PR 2).
 *
 * <p>틀린 초대 코드는 같은 사용자당 1시간에 10번까지 받는다. 넘으면 가장 오래된 틀린 입력이 1시간을 넘길 때까지
 * 확인과 참여를 모두 막는다. 확인과 참여의 틀린 입력을 함께 센다. 초대 코드 모양이 아닌 입력은 어떤 가족과도 맞을 수
 * 없어 DB를 보지 않고 틀렸다고 답하고, 횟수에는 넣지 않는다.
 */
@Service
public class FamilyInviteService {

	static final int MAX_FAILURES = 10;

	static final Duration FAILURE_WINDOW = Duration.ofHours(1);

	/** 한 가족의 최대 인원 (user-flows 2장). */
	static final int MAX_MEMBERS = 20;

	private final FamilyRepository families;

	private final MemberRepository members;

	private final UserRepository users;

	private final InviteCodeFailureRepository failures;

	private final AdvisoryLocks locks;

	private final Clock clock;

	FamilyInviteService(FamilyRepository families, MemberRepository members, UserRepository users,
			InviteCodeFailureRepository failures, AdvisoryLocks locks, Clock clock) {
		this.families = families;
		this.members = members;
		this.users = users;
		this.failures = failures;
		this.locks = locks;
		this.clock = clock;
	}

	/** 들어갈 가족을 확인한다(화면 A-08). 틀린 입력 기록은 실패 응답을 보내도 남아야 하므로 이 예외로는 롤백하지 않는다. */
	@Transactional(noRollbackFor = ApiException.class)
	public InvitePreview lookup(long userId, String rawCode) {
		// 탈퇴한 사용자의 남은 access token이면 틀린 입력을 기록하기 전에 거부한다(docs/plans/account-deletion.md).
		String myNickname = existingUser(userId).getNickname();
		String code = checkedCode(userId, rawCode);
		Family family = this.families.findByInviteCode(code).orElseThrow(() -> wrongCode(userId));
		List<Member> active = this.members.findActiveByFamily(family.getId());
		String ownerNickname = active.stream()
			.filter(member -> member.getRole() == MemberRole.OWNER)
			.map(Member::getNickname)
			.findFirst()
			.orElse(null);
		boolean myNicknameTaken = active.stream().anyMatch(member -> member.getNickname().equals(myNickname));
		return new InvitePreview(family.getName(), ownerNickname, active.size(), myNicknameTaken);
	}

	/**
	 * 초대 코드로 가족에 들어간다. 사용자마다 잠가 가족 만들기와 동시에 일어나도 가족이 둘 생기지 않게 하고, 가족 행을
	 * 잠가 두 사람이 동시에 마지막 자리에 들어와도 20명을 넘지 않게 한다.
	 */
	@Transactional(noRollbackFor = ApiException.class)
	public FamilyInfo accept(long userId, String rawCode, String requestedNickname) {
		// 탈퇴한 사용자의 남은 access token이면 틀린 입력을 기록하기 전에 거부한다. 엔티티를 읽지 않고 확인해, 잠금을
		// 기다리는 사이 탈퇴가 끝났을 때 아래에서 계정을 DB에서 다시 읽게 한다.
		if (!this.users.existsById(userId)) {
			throw new ApiException(ErrorCode.UNAUTHORIZED);
		}
		String code = checkedCode(userId, rawCode);
		this.locks.lockForTransaction(Member.membershipLockName(userId));
		User user = existingUser(userId);
		if (this.members.findActiveWithFamilyByUser(userId).isPresent()) {
			throw new ApiException(ErrorCode.ALREADY_IN_FAMILY);
		}
		Family family = this.families.findWithLockByInviteCode(code).orElseThrow(() -> wrongCode(userId));
		if (this.members.countByFamilyIdAndStatus(family.getId(), MemberStatus.ACTIVE) >= MAX_MEMBERS) {
			throw new ApiException(ErrorCode.FAMILY_FULL);
		}
		String nickname = (requestedNickname != null && !requestedNickname.isBlank()) ? requestedNickname.strip()
				: user.getNickname();
		// 가족 행을 잠근 뒤라, 같은 별명으로 동시에 들어와도 한 사람만 들어간다(유니크 제약 V13도 막는다).
		if (this.members.existsByFamilyIdAndNicknameAndStatus(family.getId(), nickname, MemberStatus.ACTIVE)) {
			throw new ApiException(ErrorCode.NICKNAME_TAKEN);
		}
		this.members.save(Member.member(family, user, nickname, this.clock.instant()));
		return FamilyInfo.from(family);
	}

	/** 계정이 없으면(탈퇴함) 401이다. 앱은 토큰을 다시 받으려다 로그인 화면으로 간다. */
	private User existingUser(long userId) {
		return this.users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
	}

	/**
	 * 막혀 있는지 보고 코드를 비교할 모양으로 바꾼다. 같은 사용자의 동시 요청이 횟수 제한을 함께 통과하지 않도록 사용자마다
	 * 잠그고 센다.
	 */
	private String checkedCode(long userId, String rawCode) {
		this.locks.lockForTransaction("invite-code-attempts:" + userId);
		Instant now = this.clock.instant();
		List<InviteCodeFailure> recent = this.failures
			.findByUserIdAndCreatedAtAfterOrderByCreatedAtAsc(userId, now.minus(FAILURE_WINDOW));
		if (recent.size() >= MAX_FAILURES) {
			Instant retryAt = recent.get(recent.size() - MAX_FAILURES).getCreatedAt().plus(FAILURE_WINDOW);
			throw ApiException.retryAfter(ErrorCode.INVITE_CODE_LOCKED, Duration.between(now, retryAt));
		}
		return InviteCodes.normalize(rawCode).orElseThrow(() -> new ApiException(ErrorCode.INVITE_CODE_INVALID));
	}

	private ApiException wrongCode(long userId) {
		Instant now = this.clock.instant();
		this.failures.deleteOlderThan(userId, now.minus(FAILURE_WINDOW));
		this.failures.save(new InviteCodeFailure(userId, now));
		return new ApiException(ErrorCode.INVITE_CODE_INVALID);
	}

	/**
	 * 초대 코드로 들어갈 가족. 가족 이름, 방장 별명, 활성 구성원 수(화면 A-08).
	 * @param myNicknameTaken 가입 때의 내 별명이 이 가족에 이미 있는지. 있으면 앱이 이 가족에서 쓸 다른 별명을 받는다
	 */
	public record InvitePreview(String familyName, @Nullable String ownerNickname, int memberCount,
			boolean myNicknameTaken) {
	}

}
