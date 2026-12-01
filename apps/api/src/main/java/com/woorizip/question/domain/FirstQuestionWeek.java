package com.woorizip.question.domain;

/**
 * 수요일 0시부터 월요일 오전 6시 전 사이에 가족을 만들 때, 방장이 2주차 질문을 언제 받을지 고른다
 * (docs/plans/questions.md). 그 밖의 시각에 만들면 고르지 않고 다음 월요일에 받는다.
 */
public enum FirstQuestionWeek {

	/** 다음 월요일 오전 6시에 2주차 질문을 받는다. 고르지 않으면 이것이다. */
	NEXT_MONDAY,

	/** 1주차를 한 주 더 두고, 그다음 월요일 오전 6시에 2주차 질문을 받는다. 가족이 다 들어올 시간을 번다. */
	FOLLOWING_MONDAY

}
