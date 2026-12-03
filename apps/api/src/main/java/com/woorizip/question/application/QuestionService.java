package com.woorizip.question.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.woorizip.answer.domain.AnswerRepository;
import com.woorizip.answer.domain.AnswerRepository.QuestionAnswerCount;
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

	private final AnswerRepository answers;

	QuestionService(FamilyQuestionRepository familyQuestions, AnswerRepository answers) {
		this.familyQuestions = familyQuestions;
		this.answers = answers;
	}

	@Transactional(readOnly = true)
	public WeeklyQuestion current(long familyId) {
		return this.familyQuestions.findFirstByFamilyIdOrderByWeekNumberDesc(familyId)
			.map(WeeklyQuestion::from)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
	}

	/** 지금까지의 질문, 최근 주차부터. 질문별 답변 수와 내 답변 여부를 함께 준다(보관함 R-01). 쿼리는 두 번이다. */
	@Transactional(readOnly = true)
	public List<ArchivedQuestion> all(long familyId, long memberId) {
		Map<Long, QuestionAnswerCount> counts = this.answers.countByQuestion(familyId, memberId)
			.stream()
			.collect(Collectors.toMap(QuestionAnswerCount::getFamilyQuestionId, Function.identity()));
		return this.familyQuestions.findByFamilyIdOrderByWeekNumberDesc(familyId)
			.stream()
			.map(question -> ArchivedQuestion.of(question, counts.get(question.getId())))
			.toList();
	}

	/**
	 * 보관함의 질문 한 줄.
	 * @param answeredByMe 요청한 구성원이 이 질문에 답했는지
	 */
	public record ArchivedQuestion(int weekNumber, String text, Instant assignedAt, long answerCount,
			boolean answeredByMe) {

		static ArchivedQuestion of(FamilyQuestion question, QuestionAnswerCount count) {
			return new ArchivedQuestion(question.getWeekNumber(), question.getQuestion().getText(),
					question.getAssignedAt(), (count != null) ? count.getAnswerCount() : 0,
					count != null && count.getMyAnswerCount() > 0);
		}

	}

	public record WeeklyQuestion(int weekNumber, String text, Instant assignedAt) {

		static WeeklyQuestion from(FamilyQuestion question) {
			return new WeeklyQuestion(question.getWeekNumber(), question.getQuestion().getText(),
					question.getAssignedAt());
		}

	}

}
