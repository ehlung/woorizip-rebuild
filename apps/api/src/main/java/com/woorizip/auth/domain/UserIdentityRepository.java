package com.woorizip.auth.domain;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserIdentityRepository extends JpaRepository<UserIdentity, Long> {

	boolean existsByProviderAndSubject(IdentityProvider provider, String subject);

	Optional<UserIdentity> findByProviderAndSubject(IdentityProvider provider, String subject);

	/** 사용자의 이 로그인 수단. 0단계는 이메일 하나뿐이다. */
	Optional<UserIdentity> findByUserIdAndProvider(long userId, IdentityProvider provider);

	/** 회원 탈퇴 때 사용자의 로그인 수단을 모두 지운다. */
	@Modifying
	@Query("DELETE FROM UserIdentity i WHERE i.user.id = :userId")
	int deleteByUserId(@Param("userId") long userId);

}
