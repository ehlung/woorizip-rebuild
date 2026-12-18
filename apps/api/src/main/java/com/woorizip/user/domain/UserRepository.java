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

	/**
	 * 화면 크기만 바꾸고 바뀐 행 수를 돌려준다. 계정이 없으면 0이다. 읽고 나서 저장하지 않고 한 번에 바꿔, 그사이 탈퇴로
	 * 계정이 지워져도 오류 대신 0이 된다.
	 */
	@Modifying
	@Query("UPDATE User u SET u.screenSize = :screenSize WHERE u.id = :id")
	int updateScreenSize(@Param("id") long id, @Param("screenSize") ScreenSize screenSize);

	/** 회원 탈퇴의 마지막에 계정 행을 지운다. 계정을 가리키는 행을 모두 지운 뒤에 부른다. */
	@Modifying
	@Query("DELETE FROM User u WHERE u.id = :id")
	int deleteUser(@Param("id") long id);

}
