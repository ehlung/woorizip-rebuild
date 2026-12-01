package com.woorizip.question.domain;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/**
 * 다음 질문을 배정할 시각을 정한다 (docs/plans/questions.md, 03-architecture 7장).
 *
 * <p>모든 가족이 매주 월요일 오전 6시(한국 시간)에 새 질문을 받는다. 1주차는 가족을 만들 때 바로 배정한다. 수요일
 * 0시부터 월요일 오전 6시 전 사이에 만들면, 방장이 2주차를 다음 월요일에 받을지 그다음 월요일에 받을지 고른다
 * ({@link FirstQuestionWeek}).
 */
public final class QuestionSchedule {

	public static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

	static final DayOfWeek DAY = DayOfWeek.MONDAY;

	static final LocalTime TIME = LocalTime.of(6, 0);

	private QuestionSchedule() {
	}

	/** 1주차를 {@code firstAssignedAt}에 배정했을 때 2주차를 배정할 시각. */
	public static Instant afterFirstWeek(Instant firstAssignedAt, FirstQuestionWeek choice) {
		ZonedDateTime next = slotAfter(firstAssignedAt);
		if (choice == FirstQuestionWeek.FOLLOWING_MONDAY && offersChoice(firstAssignedAt)) {
			next = next.plusWeeks(1);
		}
		return next.toInstant();
	}

	/**
	 * 방장이 첫 주 길이를 고를 수 있는 시각인가. 수요일 0시부터 월요일 오전 6시 전(한국 시간)이다. 월요일과 화요일에
	 * 만들면 다음 월요일까지 4일 넘게 남아 고르지 않는다.
	 */
	public static boolean offersChoice(Instant createdAt) {
		ZonedDateTime time = createdAt.atZone(ZONE);
		DayOfWeek day = time.getDayOfWeek();
		if (day == DayOfWeek.MONDAY) {
			return time.toLocalTime().isBefore(TIME);
		}
		return day != DayOfWeek.TUESDAY;
	}

	/** 2주차 이후의 질문을 {@code assignedAt}에 배정했을 때 다음 주차를 배정할 시각. */
	public static Instant afterWeek(Instant assignedAt) {
		return slotAfter(assignedAt).toInstant();
	}

	/**
	 * {@code after}보다 늦은 첫 월요일 오전 6시. 스케줄러가 늦게 돌아도 밀린 주를 한꺼번에 배정하지 않고, 다음 월요일로
	 * 넘어간다.
	 */
	private static ZonedDateTime slotAfter(Instant after) {
		ZonedDateTime slot = after.atZone(ZONE)
			.toLocalDate()
			.with(TemporalAdjusters.nextOrSame(DAY))
			.atTime(TIME)
			.atZone(ZONE);
		return slot.toInstant().isAfter(after) ? slot : slot.plusWeeks(1);
	}

}
