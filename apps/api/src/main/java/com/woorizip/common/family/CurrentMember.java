package com.woorizip.common.family;

import com.woorizip.family.domain.MemberRole;

/**
 * 가족 경로 요청의 구성원. {@link FamilyAccessInterceptor}가 "이 가족의 활성 구성원"임을 확인한 뒤에만 만들어진다.
 *
 * <p>가족 경로({@code /families/{familyId}/...})의 컨트롤러는 사용자 ID 대신 이것을 인자로 받는다(ADR 0008).
 */
public record CurrentMember(long memberId, long familyId, long userId, MemberRole role) {
}
