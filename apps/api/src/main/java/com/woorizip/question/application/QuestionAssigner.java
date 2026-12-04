package com.woorizip.question.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.woorizip.family.domain.Family;
import com.woorizip.family.domain.FamilyRepository;
import com.woorizip.notification.application.PushNotifications;
import com.woorizip.question.domain.FamilyQuestion;
import com.woorizip.question.domain.FamilyQuestionRepository;
import com.woorizip.question.domain.FirstQuestionWeek;
import com.woorizip.question.domain.Question;
import com.woorizip.question.domain.QuestionRepository;
import com.woorizip.question.domain.QuestionSchedule;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가족에 주차 질문을 배정한다 (docs/plans/questions.md, 03-architecture 7장).
 *
 * <p>질문 은행의 {@code position} 순서대로 주차마다 하나씩 배정한다. 질문 은행을 다 쓰면 더 배정하지 않는다. 스케줄러가
 * 배정하면 같은 트랜잭션에서 새 질문 알림을 저장한다(docs/plans/push.md "PR 2").
 */
@Service
public class QuestionAssigner {

	/** 스케줄러가 한 번에 꺼내는 가족 수. */
	static final int BATCH_SIZE = 100;

	private final FamilyRepository families;

	private final QuestionRepository questions;

	private final FamilyQuestionRepository familyQuestions;

	private final PushNotifications notifications;

	private final Clock clock;

	QuestionAssigner(FamilyRepository families, QuestionRepository questions,
			FamilyQuestionRepository familyQuestions, PushNotifications notifications, Clock clock) {
		this.families = families;
		this.questions = questions;
		this.familyQuestions = familyQuestions;
		this.notifications = notifications;
		this.clock = clock;
	}

	/**
	 * 가족을 만드는 트랜잭션에서 1주차 질문을 바로 배정한다. 가족을 만들면 홈에 바로 질문이 보여야 한다. 2주차 시각은
	 * 방장의 선택을 따른다.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public void assignFirstWeek(Family family, Instant now, FirstQuestionWeek choice) {
		assign(family, 1, now, choice);
	}

	/**
	 * 배정할 차례인 가족에 다음 주차 질문을 배정한다. 처리한 가족 수를 돌려준다. 서버가 여러 대여도 같은 가족을 두 번
	 * 잡지 않고({@code FOR UPDATE SKIP LOCKED}), 그래도 겹치면 {@code (family_id, week_number)} 유니크 제약이 막는다.
	 */
	@Transactional
	public int assignDue() {
		Instant now = this.clock.instant();
		List<Family> due = this.families.lockDueForQuestion(now, BATCH_SIZE);
		for (Family family : due) {
			Integer lastWeek = this.familyQuestions.findLastWeek(family.getId());
			// V6 전에 만든 가족은 여기서 1주차를 받는다. 고른 적이 없으므로 다음 월요일에 2주차를 받는다.
			assign(family, (lastWeek == null) ? 1 : lastWeek + 1, now, FirstQuestionWeek.NEXT_MONDAY)
				.ifPresent(question -> this.notifications.newQuestion(family.getId(), question, now));
		}
		return due.size();
	}

	/** 배정한 질문. 질문 은행을 다 써서 배정하지 않았으면 빈 값이다. */
	private Optional<FamilyQuestion> assign(Family family, int week, Instant now, FirstQuestionWeek firstWeek) {
		Optional<Question> question = this.questions.findByPosition(week);
		if (question.isEmpty()) {
			family.stopQuestions();
			return Optional.empty();
		}
		FamilyQuestion assigned = this.familyQuestions.save(new FamilyQuestion(family, week, question.get(), now));
		family.scheduleNextQuestion(
				(week == 1) ? QuestionSchedule.afterFirstWeek(now, firstWeek) : QuestionSchedule.afterWeek(now));
		return Optional.of(assigned);
	}

}
