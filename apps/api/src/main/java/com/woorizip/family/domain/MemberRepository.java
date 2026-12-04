package com.woorizip.family.domain;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

	/** 그 가족의 활성 구성원인 사용자의 소속. 가족 경로 권한 확인에 쓴다(ADR 0008). */
	@Query("""
			SELECT m FROM Member m
			WHERE m.family.id = :familyId AND m.user.id = :userId
			  AND m.status = com.woorizip.family.domain.MemberStatus.ACTIVE""")
	Optional<Member> findActive(@Param("familyId") long familyId, @Param("userId") long userId);

	/** 사용자가 지금 속한 가족. 0단계에는 활성 가족이 하나뿐이다(ADR 0010). */
	@Query("""
			SELECT m FROM Member m JOIN FETCH m.family
			WHERE m.user.id = :userId AND m.status = com.woorizip.family.domain.MemberStatus.ACTIVE""")
	Optional<Member> findActiveWithFamilyByUser(@Param("userId") long userId);

	/** 가족의 활성 구성원, 들어온 순서대로. */
	@Query("""
			SELECT m FROM Member m
			WHERE m.family.id = :familyId AND m.status = com.woorizip.family.domain.MemberStatus.ACTIVE
			ORDER BY m.joinedAt, m.id""")
	List<Member> findActiveByFamily(@Param("familyId") long familyId);

	long countByFamilyIdAndStatus(long familyId, MemberStatus status);

	/** 가족의 활성 구성원 가운데 이 별명이 있는지. 같은 가족 안에서는 별명이 겹치지 않는다. */
	boolean existsByFamilyIdAndNicknameAndStatus(long familyId, String nickname, MemberStatus status);

}
