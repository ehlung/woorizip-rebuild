package com.woorizip.notification.application;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.woorizip.analysis.domain.AnalysisJob;
import com.woorizip.answer.domain.Answer;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.notification.application.PushOutbox.PushNotice;
import com.woorizip.notification.domain.PushDeliveryRepository;
import com.woorizip.question.domain.FamilyQuestion;
import com.woorizip.question.domain.QuestionSchedule;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 0단계 알림 네 가지의 문구, 받는 사람, 보낼 시각 (docs/plans/push.md "PR 2"). 원인이 생기는 트랜잭션 안에서 부른다.
 *
 * <p>받는 사람은 그 가족의 활성 구성원이다(03-architecture 7장). 가족은 별명으로 부른다(docs/plans/family.md 2026-12-04).
 */
@Service
public class PushNotifications {

	/** 새 질문 알림을 보내는 시각. 출퇴근길에 볼 수 있게 한다(docs/plans/questions.md). */
	static final LocalTime NEW_QUESTION_AT = LocalTime.of(8, 0);

	/** 다시 찍은 뒤 이만큼 또 다시 찍지 않으면 가족에게 알린다(docs/plans/push.md 2026-12-03 사용자 결정). */
	static final Duration RETAKE_QUIET = Duration.ofMinutes(10);

	private final PushOutbox outbox;

	private final PushDeliveryRepository deliveries;

	private final MemberRepository members;

	PushNotifications(PushOutbox outbox, PushDeliveryRepository deliveries, MemberRepository members) {
		this.outbox = outbox;
		this.deliveries = deliveries;
		this.members = members;
	}

	/** 새 질문을 가족 전체에게 배정한 날 오전 8시에 알린다. 이미 지났으면 바로 간다. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void newQuestion(long familyId, FamilyQuestion question, Instant assignedAt) {
		Instant sendAt = assignedAt.atZone(QuestionSchedule.ZONE).toLocalDate().atTime(NEW_QUESTION_AT)
			.atZone(QuestionSchedule.ZONE)
			.toInstant();
		this.outbox.enqueue(new PushNotice("question:" + question.getId(), "이번 주 질문이 도착했어요",
				question.getQuestion().getText(), Map.of("screen", "home", "familyId", String.valueOf(familyId))),
				activeMembers(familyId, null), sendAt);
	}

	/** 그 질문에 처음 올린 답변을 작성자를 뺀 가족에게 바로 알린다. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void answerPosted(Answer answer, Instant now) {
		this.outbox.enqueue(answerNotice(answer, "posted", withSubject(answer.getMember(), "답변을 올렸어요"),
				questionText(answer)), othersInFamily(answer), now);
	}

	/**
	 * 다시 찍은 것을 작성자를 뺀 가족에게 10분 뒤 알린다. 그 답변의 아직 보내지 않은 다시 찍음 알림은 지운다. 그래서
	 * 10분 안에 또 다시 찍으면 마지막 것만 간다.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void answerRetaken(Answer answer, UUID sessionId, Instant now) {
		this.deliveries.deletePendingByCausePrefix(causeOf(answer, "retaken:"));
		this.outbox.enqueue(answerNotice(answer, "retaken:" + sessionId,
				withSubject(answer.getMember(), "답변을 다시 찍었어요"), questionText(answer)), othersInFamily(answer),
				now.plus(RETAKE_QUIET));
	}

	/** 분석이 끝난 것을 작성자에게 바로 알린다. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void analysisFinished(Answer answer, AnalysisJob job, boolean complete, Instant now) {
		PushNotice notice = complete
				? answerNotice(answer, "analyzed:" + job.getId(), "AI 정리가 끝났어요",
						(answer.getTitle() != null) ? answer.getTitle() : questionText(answer))
				: answerNotice(answer, "analysis-failed:" + job.getId(), "AI 정리가 안 됐어요", "제목과 요약을 직접 적어 주세요");
		this.outbox.enqueue(notice, List.of(answer.getMember().getId()), now);
	}

	/** 답변을 지우면 그 답변의 아직 보내지 않은 알림을 지운다. 지운 답변을 여는 알림이 가지 않게 한다. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void answerDeleted(long answerId) {
		this.deliveries.deletePendingByCausePrefix(answerCausePrefix(answerId));
	}

	/**
	 * 회원 탈퇴 때 그 답변에 관한 알림을 보낸 것까지 지운다. 알림 문구에 작성자의 별명이 들어 있다
	 * (docs/plans/account-deletion.md).
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void answerErased(long answerId) {
		this.deliveries.deleteByCausePrefix(answerCausePrefix(answerId));
	}

	private PushNotice answerNotice(Answer answer, String cause, String title, String body) {
		return new PushNotice(causeOf(answer, cause), title, body,
				Map.of("screen", "answer", "familyId", String.valueOf(answer.getFamily().getId()), "answerId",
						String.valueOf(answer.getId())));
	}

	private static String causeOf(Answer answer, String cause) {
		return answerCausePrefix(answer.getId()) + cause;
	}

	private static String answerCausePrefix(long answerId) {
		return "answer:" + answerId + ":";
	}

	private static String questionText(Answer answer) {
		return answer.getFamilyQuestion().getQuestion().getText();
	}

	private List<Long> othersInFamily(Answer answer) {
		return activeMembers(answer.getFamily().getId(), answer.getMember().getId());
	}

	private List<Long> activeMembers(long familyId, Long except) {
		return this.members.findActiveByFamily(familyId)
			.stream()
			.map(Member::getId)
			.filter(id -> !id.equals(except))
			.toList();
	}

	/** "곰돌이가 답변을 올렸어요"처럼 별명에 맞는 조사를 붙인다. 끝 글자에 받침이 있으면 "이", 없으면 "가"다. */
	static String withSubject(Member member, String predicate) {
		return member.getNickname() + subjectParticle(member.getNickname()) + " " + predicate;
	}

	static String subjectParticle(String word) {
		char last = word.charAt(word.length() - 1);
		if (last < '가' || last > '힣') {
			return "이(가)";
		}
		return ((last - '가') % 28 == 0) ? "가" : "이";
	}

}
