package com.woorizip.family.domain;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

	/**
	 * 사용자가 지금 속한 가족의 구성원 ID와 가족 ID. 엔티티를 읽지 않으므로, 잠금을 잡은 뒤 구성원을 처음 읽어 다른
	 * 트랜잭션이 바꾼 값(방장 넘기기)을 본다.
	 */
	@Query("""
			SELECT m.id AS memberId, m.family.id AS familyId FROM Member m
			WHERE m.user.id = :userId AND m.status = com.woorizip.family.domain.MemberStatus.ACTIVE""")
	Optional<Membership> findMembershipOfUser(@Param("userId") long userId);

	interface Membership {

		long getMemberId();

		long getFamilyId();

	}

	/** 구성원 행을 잠그고 읽는다. 회원 탈퇴가 끝날 때까지 이 구성원을 가리키는 행이 새로 생기지 않게 한다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT m FROM Member m WHERE m.id = :id")
	Optional<Member> lockById(@Param("id") long id);

	/** 회원 탈퇴 때 구성원 행을 지운다. 구성원을 가리키는 행을 모두 지운 뒤에 부른다. */
	@Modifying
	@Query("DELETE FROM Member m WHERE m.id = :id")
	int deleteMember(@Param("id") long id);

	/** 방장이 탈퇴하면 이 구성원이 방장이 된다. 이전 방장의 행을 지운 뒤에 부른다(활성 방장은 한 명, V1). */
	@Modifying
	@Query("UPDATE Member m SET m.role = com.woorizip.family.domain.MemberRole.OWNER WHERE m.id = :id")
	int promoteToOwner(@Param("id") long id);

	/** 가족 공간을 지울 때 남은 구성원 행(나간 기록)을 모두 지운다. */
	@Modifying
	@Query("DELETE FROM Member m WHERE m.family.id = :familyId")
	int deleteByFamilyId(@Param("familyId") long familyId);

}
