package com.woorizip.answer.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.woorizip.analysis.domain.AnalysisJobRepository;
import com.woorizip.answer.domain.AnalysisStatus;
import com.woorizip.answer.domain.Answer;
import com.woorizip.answer.domain.AnswerRepository;
import com.woorizip.answer.domain.AnswerRepository.AnswerOwner;
import com.woorizip.answer.domain.UploadSessionRepository;
import com.woorizip.answer.domain.VideoFiles;
import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ApiProblem;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.common.family.CurrentMember;
import com.woorizip.family.domain.Member;
import com.woorizip.infra.db.AdvisoryLocks;
import com.woorizip.infra.storage.StorageDeleter;
import com.woorizip.infra.storage.VideoStorage;
import com.woorizip.notification.application.PushNotifications;
import com.woorizip.reaction.application.ReactionService;
import com.woorizip.reaction.application.ReactionService.ReactionGroup;
import com.woorizip.reaction.domain.ReactionRepository;
import com.woorizip.question.domain.FamilyQuestion;
import com.woorizip.question.domain.FamilyQuestionRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 답변 보기, 고치기, 지우기 (docs/plans/answers.md "PR 2", "PR 2-2"). 가족 경로라 구성원 확인을 마친 뒤 불린다.
 * 목록에는 반응 수를, 상세에는 반응을 함께 준다("PR 3").
 *
 * <p>제목은 작성자가 고친 것, AI가 만든 것, 질문 문구 순서로 채운다(03-architecture 5장의 기본값). 영상과 썸네일은
 * 서명된 읽기 주소로 준다(ADR 0003).
 */
@Service
public class AnswerService {

	/** 재생 주소와 썸네일 주소의 유효시간. 3분 영상을 보고 다시 보기에 넉넉하게 둔다(판단). */
	static final Duration READ_URL_TTL = Duration.ofHours(1);

	static final int TITLE_MAX_LENGTH = 100;

	static final int SUMMARY_MAX_LENGTH = 2000;

	private final AnswerRepository answers;

	private final AnalysisJobRepository jobs;

	private final UploadSessionRepository sessions;

	private final FamilyQuestionRepository familyQuestions;

	private final VideoStorage storage;

	private final StorageDeleter deleter;

	private final AdvisoryLocks locks;

	private final ReactionService reactionService;

	private final ReactionRepository reactions;

	private final PushNotifications notifications;

	private final Clock clock;

	AnswerService(AnswerRepository answers, AnalysisJobRepository jobs, UploadSessionRepository sessions,
			FamilyQuestionRepository familyQuestions, VideoStorage storage, StorageDeleter deleter,
			AdvisoryLocks locks, ReactionService reactionService, ReactionRepository reactions,
			PushNotifications notifications, Clock clock) {
		this.answers = answers;
		this.jobs = jobs;
		this.sessions = sessions;
		this.familyQuestions = familyQuestions;
		this.storage = storage;
		this.deleter = deleter;
		this.locks = locks;
		this.reactionService = reactionService;
		this.reactions = reactions;
		this.notifications = notifications;
		this.clock = clock;
	}

	/** 그 주차 질문의 가족 답변, 올린 순서대로(홈 H-01, 보관함 R-02). */
	@Transactional(readOnly = true)
	public List<AnswerCard> week(CurrentMember member, int weekNumber) {
		FamilyQuestion question = this.familyQuestions.findByFamilyIdAndWeekNumber(member.familyId(), weekNumber)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
		Map<Long, Long> reactionCounts = this.reactionService.countsByAnswer(question.getId());
		return this.answers.findByFamilyQuestionIdOrderByCreatedAtAscIdAsc(question.getId())
			.stream()
			.map(answer -> AnswerCard.of(answer, member, this, reactionCounts.getOrDefault(answer.getId(), 0L)))
			.toList();
	}

	/** 답변 상세(H-04). 다른 가족의 답변은 없는 답변과 같이 404다(A-34). */
	@Transactional(readOnly = true)
	public AnswerDetail detail(CurrentMember member, long answerId) {
		return detailOf(find(member, answerId), member);
	}

	/**
	 * 작성자가 제목과 요약을 고친다. 보낸 항목만 고친다. 고친 것은 이후 분석 결과로 덮어쓰지 않는다. 작성자가 아니면
	 * 403이다(A-36).
	 * @param summary 빈 글자면 요약을 비운다
	 */
	@Transactional
	public AnswerDetail edit(CurrentMember member, long answerId, String title, String summary) {
		Answer answer = find(member, answerId);
		if (!answer.isWrittenBy(member.memberId())) {
			throw new ApiException(ErrorCode.FORBIDDEN);
		}
		String newTitle = (title != null) ? title.strip() : null;
		String newSummary = (summary != null) ? summary.strip() : null;
		validate(newTitle, newSummary, title == null && summary == null);
		Instant now = this.clock.instant();
		if (newTitle != null) {
			answer.editTitle(newTitle, now);
		}
		if (newSummary != null) {
			answer.editSummary(newSummary.isEmpty() ? null : newSummary, now);
		}
		return detailOf(answer, member);
	}

	/**
	 * 작성자가 답변을 지운다. 작성자가 아니면 403이다(A-36). 답변, 분석 작업, 업로드 세션 행은 이 트랜잭션에서 지우고,
	 * S3의 영상 폴더는 삭제 작업으로 넘긴다(03-architecture 9장). 업로드 완료와 같은 잠금을 잡아, 다시 찍기 완료와
	 * 겹쳐도 지운 답변에 영상을 붙이지 않는다.
	 */
	@Transactional
	public void delete(CurrentMember member, long answerId) {
		AnswerOwner owner = this.answers.findOwner(answerId, member.familyId())
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
		if (owner.getMemberId() != member.memberId()) {
			throw new ApiException(ErrorCode.FORBIDDEN);
		}
		this.locks.lockForTransaction(Answer.lockName(owner.getMemberId(), owner.getFamilyQuestionId()));
		// 잠금을 기다리는 동안 다른 요청이 영상을 바꾸거나 답변을 지웠을 수 있어, 잠금을 잡은 뒤에 답변을 처음 읽는다.
		Answer answer = this.answers.findByIdAndFamilyId(answerId, member.familyId())
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
		String prefix = VideoFiles.prefixOf(answer.getVideoKey());
		// 답변과 작업이 서로를 가리키므로, 답변이 작업을 가리키지 않게 먼저 반영한 뒤 작업 행을 지운다.
		answer.detachCurrentJob();
		this.answers.flush();
		this.jobs.deleteByAnswerId(answerId);
		this.sessions.deleteByAnswerId(answerId);
		this.reactions.deleteByAnswerId(answerId);
		this.notifications.answerDeleted(answerId);
		this.answers.delete(answer);
		this.deleter.schedule(prefix, this.clock.instant(), VideoFiles.DELETE_AGAIN_AFTER);
	}

	private AnswerDetail detailOf(Answer answer, CurrentMember member) {
		return AnswerDetail.of(answer, member, this, this.reactionService.groupsOf(answer.getId(), member.memberId()));
	}

	private Answer find(CurrentMember member, long answerId) {
		return this.answers.findByIdAndFamilyId(answerId, member.familyId())
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
	}

	private static void validate(String title, String summary, boolean empty) {
		List<ApiProblem.FieldError> errors = new ArrayList<>();
		if (empty) {
			errors.add(new ApiProblem.FieldError("title", "제목이나 요약 중 하나는 보내야 합니다."));
		}
		if (title != null && (title.isEmpty() || title.length() > TITLE_MAX_LENGTH)) {
			errors.add(new ApiProblem.FieldError("title", "제목은 1자 이상 " + TITLE_MAX_LENGTH + "자 이하로 적어 주세요."));
		}
		if (summary != null && summary.length() > SUMMARY_MAX_LENGTH) {
			errors.add(new ApiProblem.FieldError("summary", "요약은 " + SUMMARY_MAX_LENGTH + "자 이하로 적어 주세요."));
		}
		if (!errors.isEmpty()) {
			throw ApiException.validationFailed(errors);
		}
	}

	private String readUrl(String key) {
		return (key != null) ? this.storage.presignRead(key, READ_URL_TTL) : null;
	}

	/** 작성자가 고친 제목, AI가 만든 제목, 질문 문구 순서로 채운다. */
	private static String titleOf(Answer answer) {
		return (answer.getTitle() != null) ? answer.getTitle() : answer.getFamilyQuestion().getQuestion().getText();
	}

	/** @param nickname 가족 안에서 보이는 별명 */
	public record Author(long memberId, String nickname) {

		static Author of(Member member) {
			return new Author(member.getId(), member.getNickname());
		}

	}

	/**
	 * 답변 카드. {@code thumbnailUrl}이 비어 있으면 앱이 기본 이미지를 보여 준다.
	 * @param mine 요청한 구성원이 쓴 답변인지
	 * @param reactionCount 모든 종류를 더한 반응 수
	 */
	public record AnswerCard(long answerId, Author author, String title, @Nullable String summary,
			@Nullable String thumbnailUrl,
			AnalysisStatus analysisStatus, Instant createdAt, boolean mine, long reactionCount) {

		static AnswerCard of(Answer answer, CurrentMember member, AnswerService service, long reactionCount) {
			return new AnswerCard(answer.getId(), Author.of(answer.getMember()), titleOf(answer), answer.getSummary(),
					service.readUrl(answer.getThumbnailKey()), answer.getAnalysisStatus(), answer.getCreatedAt(),
					answer.isWrittenBy(member.memberId()), reactionCount);
		}

	}

	/**
	 * 답변 상세. {@code videoUrl}과 {@code thumbnailUrl}은 1시간 동안 쓸 수 있는 서명된 읽기 주소다.
	 * @param titleEdited 작성자가 제목을 직접 고쳤는지
	 * @param summaryEdited 작성자가 요약을 직접 고쳤는지
	 * @param reactions 네 종류 반응마다 수, 누른 구성원, 내가 눌렀는지
	 */
	public record AnswerDetail(long answerId, int weekNumber, String questionText, Author author, String title,
			boolean titleEdited, @Nullable String summary, boolean summaryEdited, String videoUrl,
			@Nullable String thumbnailUrl,
			AnalysisStatus analysisStatus, Instant createdAt, Instant updatedAt, boolean mine,
			List<ReactionGroup> reactions) {

		static AnswerDetail of(Answer answer, CurrentMember member, AnswerService service,
				List<ReactionGroup> reactions) {
			FamilyQuestion question = answer.getFamilyQuestion();
			return new AnswerDetail(answer.getId(), question.getWeekNumber(), question.getQuestion().getText(),
					Author.of(answer.getMember()), titleOf(answer), answer.getTitleEditedAt() != null,
					answer.getSummary(), answer.getSummaryEditedAt() != null, service.readUrl(answer.playableKey()),
					service.readUrl(answer.getThumbnailKey()), answer.getAnalysisStatus(), answer.getCreatedAt(),
					answer.getUpdatedAt(), answer.isWrittenBy(member.memberId()), reactions);
		}

	}

}
