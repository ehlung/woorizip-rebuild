package com.woorizip.auth.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoginFailureRepository extends JpaRepository<LoginFailure, String> {

	/** 회원 탈퇴 때 그 이메일의 로그인 실패 기록을 지운다. 기록이 없어도 된다. */
	@Modifying
	@Query("DELETE FROM LoginFailure f WHERE f.email = :email")
	int deleteByEmail(@Param("email") String email);

}
