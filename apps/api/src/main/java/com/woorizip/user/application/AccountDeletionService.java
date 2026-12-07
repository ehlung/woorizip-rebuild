package com.woorizip.user.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.woorizip.answer.domain.Answer;
import com.woorizip.answer.domain.AnswerRepository;
import com.woorizip.auth.application.LoginService;
import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.family.domain.MemberRole;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.user.domain.User;
import com.woorizip.user.domain.UserRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 탈퇴 (03-architecture 9장, docs/plans/account-deletion.md).
 *
 * <p>비밀번호를 다시 확인한 뒤, 한 트랜잭션에서 내 데이터와 계정의 DB 행을 모두 지우고 S3 파일을 지울 삭제 작업을
 * 저장한다. 비밀번호 확인과 삭제는 트랜잭션을 나눈다. 틀린 횟수는 실패 응답 뒤에도 남아야 하고, 삭제는 도중에 실패하면
 * 모두 되돌려야 한다.
 */
@Service
public class AccountDeletionService {

	private final LoginService passwords;

	private final UserRepository users;

	private final MemberRepository members;

	private final AnswerRepository answers;

	private final MemberErasure memberErasure;

	private final AccountErasure accountErasure;

	private final AdvisoryLocks locks;

	private final TransactionTemplate transaction;

	private final Clock clock;

	AccountDeletionService(LoginService passwords, UserRepository users, MemberRepository members,
			AnswerRepository answers, MemberErasure memberErasure, AccountErasure accountErasure, AdvisoryLocks locks,
			TransactionTemplate transaction, Clock clock) {
		this.passwords = passwords;
		this.users = users;
		this.members = members;
		this.answers = answers;
		this.memberErasure = memberErasure;
		this.accountErasure = accountErasure;
		this.locks = locks;
		this.transaction = transaction;
		this.clock = clock;
	}

	/** 확인 화면(M-09)에 보여 줄 것. 조회한 때의 상태이고, 탈퇴는 실행하는 때의 상태로 다시 정한다. */
	@Transactional(readOnly = true)
	public DeletionPreview preview(long userId) {
		if (!this.users.existsById(userId)) {
			throw new ApiException(ErrorCode.UNAUTHORIZED);
		}
		return this.members.findActiveWithFamilyByUser(userId).map(member -> {
			List<Member> remaining = this.memberErasure.remainingOf(member.getFamily().getId(), member.getId());
			String nextOwner = (member.getRole() == MemberRole.OWNER && !remaining.isEmpty())
					? remaining.getFirst().getNickname() : null;
			return new DeletionPreview(this.answers.countByMemberId(member.getId()), nextOwner, remaining.isEmpty());
		}).orElse(new DeletionPreview(0, null, false));
	}

	/** 비밀번호를 다시 확인하고 계정과 내 데이터를 지운다. */
	public void delete(long userId, String password) {
		this.passwords.confirmPassword(userId, password);
		this.transaction.executeWithoutResult(status -> erase(userId, this.clock.instant()));
	}

	/**
	 * 잠금은 내 답변의 advisory lock, 가족 소속 잠금, 계정 행, 가족 행, 구성원 행 순서로 잡는다. advisory lock을 행 잠금보다
	 * 먼저 잡는 것은 다른 곳과 같다(docs/plans/answers.md "PR 4-1"). 각 잠금의 이유는 docs/plans/account-deletion.md
	 * "PR 1"에 있다.
	 */
	private void erase(long userId, Instant now) {
		// 다른 구성원의 반응, 분석 결과 반영, lease 만료가 같은 답변 잠금을 잡고 답변을 읽는다. 먼저 잡아 두면 그쪽은 탈퇴가
		// 끝난 뒤 답변이 없는 것을 보고 멈춘다.
		this.members.findMembershipOfUser(userId)
			.ifPresent(membership -> this.answers.findQuestionIdsOfMember(membership.getMemberId())
				.forEach(questionId -> this.locks
					.lockForTransaction(Answer.lockName(membership.getMemberId(), questionId))));
		// 같은 사용자의 가족 만들기, 초대 코드로 참여와 하나씩 처리한다. 그쪽은 탈퇴가 끝난 뒤 계정이 없는 것을 보고 멈춘다.
		this.locks.lockForTransaction(Member.membershipLockName(userId));
		User user = this.users.lockById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
		this.members.findMembershipOfUser(userId)
			.ifPresent(membership -> this.memberErasure.erase(membership.getMemberId(), membership.getFamilyId(), now));
		this.accountErasure.erase(user);
	}

	/**
	 * 탈퇴 확인 화면(M-09)에 보여 줄 것.
	 * @param answerCount 지워질 내 답변 수
	 * @param nextOwnerNickname 내가 방장이면 넘겨받을 구성원의 별명. 방장이 아니거나 남는 구성원이 없으면 null이다
	 * @param deletesFamily 내가 마지막 구성원이라 가족 공간도 지워지는지
	 */
	public record DeletionPreview(long answerCount, @Nullable String nextOwnerNickname, boolean deletesFamily) {
	}

}
