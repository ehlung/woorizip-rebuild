package com.woorizip.auth.domain;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SignupTicketRepository extends JpaRepository<SignupTicket, Long> {

	/** 같은 확인 값으로 동시에 가입해도 한 번만 쓰이도록 잠근다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<SignupTicket> findByTokenHash(String tokenHash);

	/** 회원 탈퇴 때 그 이메일의 가입 확인 값을 지운다. */
	@Modifying
	@Query("DELETE FROM SignupTicket t WHERE t.email = :email")
	int deleteByEmail(@Param("email") String email);

}
