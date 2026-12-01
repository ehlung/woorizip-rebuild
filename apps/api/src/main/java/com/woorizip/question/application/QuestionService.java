package com.woorizip.question.application;

import java.time.Instant;
import java.util.List;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.question.domain.FamilyQuestion;
import com.woorizip.question.domain.FamilyQuestionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 가족의 이번 주 질문과 지금까지의 질문 (user-flows H-01, R-01). 가족 경로라 구성원 확인을 마친 뒤 불린다. */
@Service
public class QuestionService {

	private final FamilyQuestionRepository familyQuestions;

	QuestionService(FamilyQuestionRepository familyQuestions) {
		this.familyQuestions = familyQuestions;
	}

	@Transactional(readOnly = true)
	public WeeklyQuestion current(long familyId) {
		return this.familyQuestions.findFirstByFamilyIdOrderByWeekNumberDesc(familyId)
			.map(WeeklyQuestion::from)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
	}

	@Transactional(readOnly = true)
	public List<WeeklyQuestion> all(long familyId) {
		return this.familyQuestions.findByFamilyIdOrderByWeekNumberDesc(familyId)
			.stream()
			.map(WeeklyQuestion::from)
			.toList();
	}

	public record WeeklyQuestion(int weekNumber, String text, Instant assignedAt) {

		static WeeklyQuestion from(FamilyQuestion question) {
			return new WeeklyQuestion(question.getWeekNumber(), question.getQuestion().getText(),
					question.getAssignedAt());
		}

	}

}
