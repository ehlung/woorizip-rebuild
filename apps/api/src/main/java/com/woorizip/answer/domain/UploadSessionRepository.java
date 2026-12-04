package com.woorizip.answer.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UploadSessionRepository extends JpaRepository<UploadSession, UUID> {

	/** {@code since} 이후에 발급한 다시 찍기 세션 수. 업로드를 시작하지 않은 세션도 센다(03-architecture 4장). */
	long countByMemberIdAndFamilyQuestionIdAndRetakeTrueAndCreatedAtGreaterThanEqual(long memberId,
			long familyQuestionId, Instant since);

	/** 답변을 지울 때 그 답변을 만든 업로드 세션을 모두 지운다. 올라간 원본은 uploads/ 수명 주기 규칙이 지운다. */
	@Modifying
	@Query("DELETE FROM UploadSession s WHERE s.answer.id = :answerId")
	int deleteByAnswerId(@Param("answerId") long answerId);

	/** 이 구성원이 받은 업로드 세션 전부. 완료되지 않은 세션도 들어간다. */
	List<UploadSession> findByMemberId(long memberId);

	/** 회원 탈퇴 때 구성원의 업로드 세션을 모두 지운다. */
	@Modifying
	@Query("DELETE FROM UploadSession s WHERE s.member.id = :memberId")
	int deleteByMemberId(@Param("memberId") long memberId);

}
