package com.woorizip.question.domain;

import static com.woorizip.question.domain.FirstQuestionWeek.FOLLOWING_MONDAY;
import static com.woorizip.question.domain.FirstQuestionWeek.NEXT_MONDAY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** 다음 질문을 배정할 시각 (docs/plans/questions.md). 2026-12-07은 월요일이다. */
class QuestionScheduleTest {

	@Test
	void 수요일부터_월요일_오전_6시_전에_만들면_방장이_2주차를_고른다() {
		assertThat(QuestionSchedule.offersChoice(kst("2026-12-02T00:00"))).isTrue();
		assertThat(QuestionSchedule.offersChoice(kst("2026-12-06T23:00"))).isTrue();
		assertThat(QuestionSchedule.offersChoice(kst("2026-12-07T05:59"))).isTrue();
		assertThat(QuestionSchedule.offersChoice(kst("2026-12-07T06:00"))).isFalse();
		assertThat(QuestionSchedule.offersChoice(kst("2026-12-01T23:59"))).isFalse();
	}

	@Test
	void 고를_수_있는_때에_다음_월요일을_고르면_다음_월요일에_받는다() {
		assertThat(QuestionSchedule.afterFirstWeek(kst("2026-12-06T10:00"), NEXT_MONDAY))
			.isEqualTo(kst("2026-12-07T06:00"));
		assertThat(QuestionSchedule.afterFirstWeek(kst("2026-12-07T05:00"), NEXT_MONDAY))
			.isEqualTo(kst("2026-12-07T06:00"));
	}

	@Test
	void 고를_수_있는_때에_그다음_월요일을_고르면_1주차를_한_주_더_둔다() {
		assertThat(QuestionSchedule.afterFirstWeek(kst("2026-12-02T10:00"), FOLLOWING_MONDAY))
			.isEqualTo(kst("2026-12-14T06:00"));
		assertThat(QuestionSchedule.afterFirstWeek(kst("2026-12-07T05:00"), FOLLOWING_MONDAY))
			.isEqualTo(kst("2026-12-14T06:00"));
	}

	@Test
	void 월요일_오전_6시부터_화요일까지_만들면_고르지_않고_다음_월요일에_받는다() {
		assertThat(QuestionSchedule.afterFirstWeek(kst("2026-12-07T06:00"), FOLLOWING_MONDAY))
			.isEqualTo(kst("2026-12-14T06:00"));
		assertThat(QuestionSchedule.afterFirstWeek(kst("2026-12-08T23:00"), FOLLOWING_MONDAY))
			.isEqualTo(kst("2026-12-14T06:00"));
	}

	@Test
	void 배정한_뒤에는_다음_월요일_오전_6시이고_늦게_배정해도_밀린_주를_건너뛴다() {
		assertThat(QuestionSchedule.afterWeek(kst("2026-12-07T06:00"))).isEqualTo(kst("2026-12-14T06:00"));
		assertThat(QuestionSchedule.afterWeek(kst("2026-12-07T06:00:30"))).isEqualTo(kst("2026-12-14T06:00"));
		// 스케줄러가 멈췄다가 수요일에 돌면, 밀린 주를 한꺼번에 배정하지 않고 다음 월요일로 간다.
		assertThat(QuestionSchedule.afterWeek(kst("2026-12-16T09:00"))).isEqualTo(kst("2026-12-21T06:00"));
	}

	private static Instant kst(String localDateTime) {
		return LocalDateTime.parse(localDateTime).atZone(QuestionSchedule.ZONE).toInstant();
	}

}
