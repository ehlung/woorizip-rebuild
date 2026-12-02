package com.woorizip.answer.domain;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UploadSessionRepository extends JpaRepository<UploadSession, UUID> {

	/** {@code since} 이후에 발급한 다시 찍기 세션 수. 업로드를 시작하지 않은 세션도 센다(03-architecture 4장). */
	long countByMemberIdAndFamilyQuestionIdAndRetakeTrueAndCreatedAtGreaterThanEqual(long memberId,
			long familyQuestionId, Instant since);

}
