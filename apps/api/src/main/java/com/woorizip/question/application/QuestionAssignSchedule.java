package com.woorizip.question.application;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 배정할 차례인 가족에 주차 질문을 배정한다. 테스트는 이 스케줄을 끄고 {@link QuestionAssigner#assignDue()}를 직접
 * 부른다({@code woorizip.questions.assigner.enabled=false}).
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "woorizip.questions.assigner.enabled", havingValue = "true", matchIfMissing = true)
class QuestionAssignSchedule {

	private final QuestionAssigner assigner;

	QuestionAssignSchedule(QuestionAssigner assigner) {
		this.assigner = assigner;
	}

	@Scheduled(fixedDelayString = "${woorizip.questions.assigner.delay-ms:60000}")
	void assign() {
		this.assigner.assignDue();
	}

}
