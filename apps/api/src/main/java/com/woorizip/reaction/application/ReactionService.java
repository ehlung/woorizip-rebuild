package com.woorizip.reaction.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.woorizip.answer.domain.Answer;
import com.woorizip.answer.domain.AnswerRepository;
import com.woorizip.answer.domain.AnswerRepository.AnswerOwner;
import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.common.family.CurrentMember;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.reaction.domain.Reaction;
import com.woorizip.reaction.domain.ReactionRepository;
import com.woorizip.reaction.domain.ReactionType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 답변에 반응을 남기고 취소한다 (docs/plans/answers.md "PR 3: 반응"). 가족 경로라 구성원 확인을 마친 뒤 불린다.
 *
 * <p>같은 요청을 여러 번 보내도 결과가 같고, 응답으로 그 답변의 반응을 돌려준다. 앱은 누르는 즉시 화면을 바꾸고 이
 * 응답으로 맞춘다(03-architecture 10장).
 */
@Service
public class ReactionService {

	private final ReactionRepository reactions;

	private final AnswerRepository answers;

	private final MemberRepository members;

	private final AdvisoryLocks locks;

	private final Clock clock;

	ReactionService(ReactionRepository reactions, AnswerRepository answers, MemberRepository members,
			AdvisoryLocks locks, Clock clock) {
		this.reactions = reactions;
		this.answers = answers;
		this.members = members;
		this.locks = locks;
		this.clock = clock;
	}

	/** 반응을 남긴다. 이미 남겼으면 그대로 둔다. */
	@Transactional
	public List<ReactionGroup> add(CurrentMember member, long answerId, ReactionType type) {
		lockAnswerOfOthers(member, answerId);
		if (!this.reactions.existsByAnswerIdAndMemberIdAndType(answerId, member.memberId(), type)) {
			Answer answer = this.answers.getReferenceById(answerId);
			Member reactor = this.members.getReferenceById(member.memberId());
			this.reactions.save(new Reaction(answer, reactor, type, this.clock.instant()));
		}
		return groupsOf(answerId, member.memberId());
	}

	/** 반응을 취소한다. 남긴 적이 없어도 성공이다. */
	@Transactional
	public List<ReactionGroup> remove(CurrentMember member, long answerId, ReactionType type) {
		lockAnswerOfOthers(member, answerId);
		this.reactions.deleteOne(answerId, member.memberId(), type);
		return groupsOf(answerId, member.memberId());
	}

	/**
	 * 답변의 반응. 네 종류 모두 수, 누른 구성원(누른 순서), 요청한 구성원이 눌렀는지를 준다. 답변 상세도 이 모양을 쓴다.
	 */
	@Transactional(readOnly = true)
	public List<ReactionGroup> groupsOf(long answerId, long viewerMemberId) {
		Map<ReactionType, List<Reactor>> byType = new EnumMap<>(ReactionType.class);
		for (Reaction reaction : this.reactions.findWithMembers(answerId)) {
			byType.computeIfAbsent(reaction.getType(), type -> new ArrayList<>()).add(Reactor.of(reaction.getMember()));
		}
		List<ReactionGroup> groups = new ArrayList<>();
		for (ReactionType type : ReactionType.values()) {
			List<Reactor> reactors = byType.getOrDefault(type, List.of());
			boolean mine = reactors.stream().anyMatch(reactor -> reactor.memberId() == viewerMemberId);
			groups.add(new ReactionGroup(type, reactors.size(), mine, reactors));
		}
		return groups;
	}

	/** 한 주차 질문의 답변별 반응 수. 반응이 없는 답변은 빠진다. */
	@Transactional(readOnly = true)
	public Map<Long, Long> countsByAnswer(long familyQuestionId) {
		return this.reactions.countByAnswer(familyQuestionId)
			.stream()
			.collect(Collectors.toMap(ReactionRepository.AnswerReactionCount::getAnswerId,
					ReactionRepository.AnswerReactionCount::getReactionCount));
	}

	/**
	 * 가족 안의 다른 사람 답변인지 확인하고, 답변 삭제와 다시 찍기 완료와 같은 잠금을 잡는다. 잠금을 잡은 뒤에 답변이
	 * 아직 있는지 다시 본다. 지우는 중인 답변에 반응이 들어가 삭제가 외래 키에 막히지 않게 한다.
	 */
	private void lockAnswerOfOthers(CurrentMember member, long answerId) {
		AnswerOwner owner = this.answers.findOwner(answerId, member.familyId())
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
		if (owner.getMemberId() == member.memberId()) {
			throw new ApiException(ErrorCode.FORBIDDEN);
		}
		this.locks.lockForTransaction(Answer.lockName(owner.getMemberId(), owner.getFamilyQuestionId()));
		if (!this.answers.existsById(answerId)) {
			throw new ApiException(ErrorCode.NOT_FOUND);
		}
	}

	/** 반응을 누른 구성원. */
	/** @param nickname 가족 안에서 보이는 별명 */
	public record Reactor(long memberId, String nickname) {

		static Reactor of(Member member) {
			return new Reactor(member.getId(), member.getNickname());
		}

	}

	/**
	 * 반응 종류 하나.
	 * @param mine 요청한 구성원이 이 종류를 눌렀는지
	 * @param members 누른 구성원, 누른 순서대로
	 */
	public record ReactionGroup(ReactionType type, int count, boolean mine, List<Reactor> members) {
	}

}
