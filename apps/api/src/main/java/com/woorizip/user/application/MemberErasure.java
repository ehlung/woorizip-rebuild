package com.woorizip.user.application;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.woorizip.analysis.domain.AnalysisJobRepository;
import com.woorizip.answer.domain.AnswerRepository;
import com.woorizip.answer.domain.AnswerRepository.MemberAnswer;
import com.woorizip.answer.domain.UploadSession;
import com.woorizip.answer.domain.UploadSessionRepository;
import com.woorizip.answer.domain.VideoFiles;
import com.woorizip.family.domain.FamilyRepository;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import com.woorizip.family.domain.MemberRole;
import com.woorizip.infra.storage.StorageDeleter;
import com.woorizip.notification.application.PushNotifications;
import com.woorizip.notification.domain.PushDeviceRepository;
import com.woorizip.question.domain.FamilyQuestionRepository;
import com.woorizip.reaction.domain.ReactionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 탈퇴하는 구성원의 가족 쪽 데이터를 지운다(03-architecture 9장, docs/plans/account-deletion.md). 방장이면 가장 먼저
 * 들어온 구성원에게 방장을 넘기고, 마지막 구성원이면 가족 공간을 지운다. DB 행은 바로 지우고, S3 파일은 삭제 작업에
 * 넣는다.
 */
@Component
class MemberErasure {

	private final MemberRepository members;

	private final FamilyRepository families;

	private final FamilyQuestionRepository familyQuestions;

	private final AnswerRepository answers;

	private final UploadSessionRepository sessions;

	private final AnalysisJobRepository jobs;

	private final ReactionRepository reactions;

	private final PushDeviceRepository devices;

	private final PushNotifications notifications;

	private final StorageDeleter deleter;

	MemberErasure(MemberRepository members, FamilyRepository families, FamilyQuestionRepository familyQuestions,
			AnswerRepository answers, UploadSessionRepository sessions, AnalysisJobRepository jobs,
			ReactionRepository reactions, PushDeviceRepository devices, PushNotifications notifications,
			StorageDeleter deleter) {
		this.members = members;
		this.families = families;
		this.familyQuestions = familyQuestions;
		this.answers = answers;
		this.sessions = sessions;
		this.jobs = jobs;
		this.reactions = reactions;
		this.devices = devices;
		this.notifications = notifications;
		this.deleter = deleter;
	}

	/** 이 구성원이 떠나면 남는 활성 구성원, 들어온 순서대로. 첫 번째가 다음 방장이다. */
	List<Member> remainingOf(long familyId, long memberId) {
		return this.members.findActiveByFamily(familyId).stream().filter(other -> other.getId() != memberId).toList();
	}

	/**
	 * 가족 행과 구성원 행을 잠근 뒤 구성원을 처음 읽는다. 그래서 같은 가족의 다른 구성원이 먼저 탈퇴하며 넘긴 방장도
	 * 본다.
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	void erase(long memberId, long familyId, Instant now) {
		// 참여와 다른 구성원의 탈퇴도 가족 행을 잠그므로 하나씩 처리된다. 마지막 두 구성원이 동시에 탈퇴해도 나중 쪽은
		// 남은 구성원이 없는 것을 보고 가족 공간을 지운다.
		this.families.lockById(familyId).orElseThrow();
		// 같은 사용자가 다른 기기에서 반응을 남기거나 기기를 등록해도, 이 구성원을 가리키는 행은 탈퇴가 끝날 때까지 생기지
		// 않는다.
		Member member = this.members.lockById(memberId).orElseThrow();
		List<Member> remaining = remainingOf(familyId, memberId);

		Set<String> paths = new LinkedHashSet<>();
		// 완료되지 않은 세션도 넣는다. 다른 기기의 업로드 완료가 탈퇴와 겹쳐 영상이 탈퇴 뒤에 복사되면 두 번째 실행이 지운다.
		for (UploadSession session : this.sessions.findByMemberId(memberId)) {
			paths.add(VideoFiles.prefixOf(session.videoKey()));
			paths.add(session.getUploadKey());
		}
		for (MemberAnswer answer : this.answers.findVideosOfMember(memberId)) {
			// V9 전에 만든 로컬 답변은 세션의 경로와 영상 키가 달라 따로 넣는다.
			paths.add(VideoFiles.prefixOf(answer.getVideoKey()));
			this.notifications.answerErased(answer.getId());
		}
		this.answers.detachJobsOfMember(memberId);
		this.jobs.deleteOfMemberAnswers(memberId);
		this.reactions.deleteOfMember(memberId);
		this.sessions.deleteByMemberId(memberId);
		this.answers.deleteByMemberId(memberId);
		this.devices.deleteByMemberId(memberId);
		this.members.deleteMember(memberId);

		if (remaining.isEmpty()) {
			this.familyQuestions.deleteByFamilyId(familyId);
			this.members.deleteByFamilyId(familyId);
			this.families.deleteFamily(familyId);
		}
		else if (member.getRole() == MemberRole.OWNER) {
			this.members.promoteToOwner(remaining.getFirst().getId());
		}
		// 취소된 분석 작업의 워커가 lease 안에 늦게 올린 파일까지, lease가 끝난 뒤 한 번 더 지운다.
		paths.forEach(path -> this.deleter.schedule(path, now, VideoFiles.DELETE_AGAIN_AFTER));
	}

}
