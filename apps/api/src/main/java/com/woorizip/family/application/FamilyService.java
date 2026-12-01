package com.woorizip.family.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.family.domain.Family;
import com.woorizip.family.domain.FamilyRepository;
import com.woorizip.family.domain.InviteCodes;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.family.domain.MemberRole;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.question.application.QuestionAssigner;
import com.woorizip.question.domain.FirstQuestionWeek;
import com.woorizip.user.domain.User;
import com.woorizip.user.domain.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가족 만들기와 조회 (user-flows A·F, docs/plans/family.md).
 *
 * <p>가족 경로의 조회는 {@code FamilyAccessInterceptor}가 구성원 확인을 마친 뒤에 불린다. 여기서는 가족 ID만으로 찾는다.
 */
@Service
public class FamilyService {

	/** 초대 코드가 겹칠 때 다시 만드는 횟수. 코드는 약 8,529억 가지라 겹칠 일이 거의 없다. */
	private static final int INVITE_CODE_ATTEMPTS = 5;

	private final FamilyRepository families;

	private final MemberRepository members;

	private final UserRepository users;

	private final AdvisoryLocks locks;

	private final QuestionAssigner questions;

	private final Clock clock;

	FamilyService(FamilyRepository families, MemberRepository members, UserRepository users, AdvisoryLocks locks,
			QuestionAssigner questions, Clock clock) {
		this.families = families;
		this.members = members;
		this.users = users;
		this.locks = locks;
		this.questions = questions;
		this.clock = clock;
	}

	/**
	 * 가족을 만들고 만든 사람을 방장으로 넣는다. 0단계에는 한 사용자가 활성 가족 하나에만 속하므로(ADR 0010), 이미
	 * 가족이 있으면 거부한다. 같은 사용자가 동시에 두 번 요청해도 가족이 둘 생기지 않도록 사용자마다 잠그고 확인한다.
	 * 1주차 질문도 함께 배정한다(docs/plans/questions.md).
	 */
	@Transactional
	public FamilyInfo create(long userId, String name, String relation, FirstQuestionWeek firstQuestionWeek) {
		this.locks.lockForTransaction("family-membership:" + userId);
		if (this.members.findActiveWithFamilyByUser(userId).isPresent()) {
			throw new ApiException(ErrorCode.ALREADY_IN_FAMILY);
		}
		User user = this.users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
		Instant now = this.clock.instant();
		Family family = this.families.save(new Family(name.strip(), newInviteCode(), now));
		this.members.save(Member.owner(family, user, relation.strip(), now));
		// 가족을 만들면 홈에 바로 이번 주 질문이 보이도록 1주차 질문을 같은 트랜잭션에서 배정한다.
		this.questions.assignFirstWeek(family, now,
				(firstQuestionWeek != null) ? firstQuestionWeek : FirstQuestionWeek.NEXT_MONDAY);
		return FamilyInfo.from(family);
	}

	@Transactional(readOnly = true)
	public FamilyInfo get(long familyId) {
		return this.families.findById(familyId)
			.map(FamilyInfo::from)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
	}

	@Transactional(readOnly = true)
	public List<MemberInfo> members(long familyId) {
		return this.members.findActiveByFamily(familyId).stream().map(MemberInfo::from).toList();
	}

	private String newInviteCode() {
		for (int i = 0; i < INVITE_CODE_ATTEMPTS; i++) {
			String code = InviteCodes.newCode();
			if (!this.families.existsByInviteCode(code)) {
				return code;
			}
		}
		throw new IllegalStateException("초대 코드를 " + INVITE_CODE_ATTEMPTS + "번 만들었지만 모두 이미 쓰고 있다");
	}

	public record FamilyInfo(long familyId, String name, String inviteCode, Instant createdAt) {

		static FamilyInfo from(Family family) {
			return new FamilyInfo(family.getId(), family.getName(), family.getInviteCode(), family.getCreatedAt());
		}

	}

	public record MemberInfo(long memberId, String name, String relation, MemberRole role) {

		static MemberInfo from(Member member) {
			return new MemberInfo(member.getId(), member.getName(), member.getRelation(), member.getRole());
		}

	}

}
