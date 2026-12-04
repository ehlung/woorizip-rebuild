package com.woorizip.user.domain;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

	/** 계정 행을 잠그고 읽는다. 회원 탈퇴가 끝날 때까지 이 계정을 가리키는 행이 새로 생기지 않게 한다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT u FROM User u WHERE u.id = :id")
	Optional<User> lockById(@Param("id") long id);

	/** 회원 탈퇴의 마지막에 계정 행을 지운다. 계정을 가리키는 행을 모두 지운 뒤에 부른다. */
	@Modifying
	@Query("DELETE FROM User u WHERE u.id = :id")
	int deleteUser(@Param("id") long id);

}
