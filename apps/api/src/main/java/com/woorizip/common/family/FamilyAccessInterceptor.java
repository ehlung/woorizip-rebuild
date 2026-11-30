package com.woorizip.common.family;

import java.util.Map;

import com.woorizip.common.error.ApiException;
import com.woorizip.common.error.ErrorCode;
import com.woorizip.common.security.CurrentUser;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * 가족 경로({@code /families/{familyId}/...})의 모든 요청에서, 요청한 사용자가 그 가족의 활성 구성원인지 먼저 확인한다
 * (ADR 0008, docs/plans/family.md).
 *
 * <p>구성원이 아니면 가족이 없을 때와 같은 404로 답한다. 403으로 답하면 그 ID의 가족이 있다는 것이 드러난다. 확인을
 * 통과하면 {@link CurrentMember}를 요청에 넣어 컨트롤러가 인자로 받게 한다.
 *
 * <p>가족 경로의 경로 변수 이름은 {@code familyId}로 쓴다. 다른 이름이면 모든 요청이 404가 되고, 가족 경로 전체를
 * 순회하는 테스트(A-33)가 이를 잡는다.
 */
class FamilyAccessInterceptor implements HandlerInterceptor {

	static final String CURRENT_MEMBER = CurrentMember.class.getName();

	private final MemberRepository members;

	FamilyAccessInterceptor(MemberRepository members) {
		this.members = members;
	}

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		long familyId = familyId(request);
		long userId = CurrentUser.current().id();
		Member member = this.members.findActive(familyId, userId).orElseThrow(FamilyAccessInterceptor::notFound);
		request.setAttribute(CURRENT_MEMBER, new CurrentMember(member.getId(), familyId, userId, member.getRole()));
		return true;
	}

	private static long familyId(HttpServletRequest request) {
		@SuppressWarnings("unchecked")
		Map<String, String> variables = (Map<String, String>) request
			.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
		String raw = (variables != null) ? variables.get("familyId") : null;
		try {
			return Long.parseLong(raw);
		}
		catch (NumberFormatException ex) {
			throw notFound();
		}
	}

	private static ApiException notFound() {
		return new ApiException(ErrorCode.NOT_FOUND);
	}

}
