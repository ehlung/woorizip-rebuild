package com.woorizip.auth.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmailCodeRepository extends JpaRepository<EmailCode, Long> {

	/** 그 이메일의 가장 최근 코드. 동시에 확인해도 틀린 횟수가 빠지지 않게 잠근다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<EmailCode> findFirstByPurposeAndEmailOrderByCreatedAtDescIdDesc(EmailCodePurpose purpose, String email);

	/** 그 이메일로 {@code after} 이후에 만든 코드의 시각. 최근 것부터. 비밀번호 재설정의 요청 횟수 제한에 쓴다. */
	@Query("""
			SELECT c.createdAt FROM EmailCode c
			WHERE c.purpose = :purpose AND c.email = :email AND c.createdAt > :after
			ORDER BY c.createdAt DESC
			""")
	List<Instant> findCreatedTimesAfter(@Param("purpose") EmailCodePurpose purpose, @Param("email") String email,
			@Param("after") Instant after);

	/** 회원 탈퇴 때 그 이메일의 인증 코드 기록을 지운다. */
	@Modifying
	@Query("DELETE FROM EmailCode c WHERE c.email = :email")
	int deleteByEmail(@Param("email") String email);

}
