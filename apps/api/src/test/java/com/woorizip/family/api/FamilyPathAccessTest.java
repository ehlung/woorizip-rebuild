package com.woorizip.family.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.common.family.CurrentMember;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * A-33: 가족 경로의 API 전체에 대해, 다른 가족의 구성원과 가족이 없는 사용자가 요청하면 404를 받는다.
 *
 * <p>등록된 API 목록에서 {@code /families/{...}}로 시작하는 경로를 모두 찾아 검사한다. 가족 API를 새로 만들면 이
 * 테스트가 그 API도 함께 검사한다. 요청 본문이 필요한 API도 권한 확인이 본문 검사보다 먼저라 빈 본문으로 404를 받는다.
 *
 * <p>가족 경로의 API가 모두 {@link CurrentMember}를 인자로 받는지도 확인한다. 이 값은 권한 확인 인터셉터만 만들므로,
 * 인터셉터의 경로 판단이 컨트롤러와 어긋나 확인을 건너뛰어도 컨트롤러는 실행되지 못하고 오류가 난다. Spring 문서가
 * 인터셉터를 보안 계층으로 쓸 때 경고하는 경우를 이렇게 막는다(docs/plans/family.md).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class })
class FamilyPathAccessTest {

	private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([^}]+)}");

	@Autowired
	FamilyTestSupport api;

	@Autowired
	MockMvc mvc;

	@Autowired
	@Qualifier("requestMappingHandlerMapping")
	RequestMappingHandlerMapping mappings;

	@Test
	void A33_가족_경로의_모든_API는_다른_가족_구성원과_가족이_없는_사용자에게_404다() throws Exception {
		long familyId = this.api.createFamily(this.api.newUser("엄마"), "우리집", "엄마");
		String outsider = this.api.newUser("이웃");
		this.api.createFamily(outsider, "옆집", "아빠");
		String noFamily = this.api.newUser("손님");

		List<String> checked = new ArrayList<>();
		for (Endpoint endpoint : familyEndpoints()) {
			String uri = endpoint.uri(familyId);
			for (String token : List.of(outsider, noFamily)) {
				this.mvc
					.perform(MockMvcRequestBuilders.request(endpoint.method(), uri)
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.code").value("NOT_FOUND"));
			}
			checked.add(endpoint.method() + " " + endpoint.pattern());
		}

		// 검사할 API를 하나도 찾지 못해 그냥 통과하는 일이 없게, 지금 있는 가족 API가 들어 있는지 본다.
		assertThat(checked).contains("GET /families/{familyId}", "GET /families/{familyId}/members");
	}

	@Test
	void 가족_경로의_API는_모두_확인된_구성원을_인자로_받는다() {
		List<String> missing = new ArrayList<>();
		List<String> checked = new ArrayList<>();
		this.mappings.getHandlerMethods().forEach((info, handler) -> {
			if (info.getPatternValues().stream().noneMatch(pattern -> pattern.startsWith("/families/{"))) {
				return;
			}
			String name = handler.getBeanType().getSimpleName() + "." + handler.getMethod().getName();
			checked.add(name);
			if (!takesCurrentMember(handler)) {
				missing.add(name);
			}
		});

		assertThat(checked).isNotEmpty();
		assertThat(missing).as("CurrentMember를 받지 않는 가족 경로 API").isEmpty();
	}

	private static boolean takesCurrentMember(HandlerMethod handler) {
		return Arrays.stream(handler.getMethodParameters())
			.anyMatch(parameter -> parameter.getParameterType() == CurrentMember.class);
	}

	private List<Endpoint> familyEndpoints() {
		List<Endpoint> endpoints = new ArrayList<>();
		for (RequestMappingInfo info : this.mappings.getHandlerMethods().keySet()) {
			Set<RequestMethod> methods = info.getMethodsCondition().getMethods();
			for (String pattern : info.getPatternValues()) {
				if (!pattern.startsWith("/families/{")) {
					continue;
				}
				// 권한 확인은 경로 변수 이름 familyId로 가족을 찾는다. 다른 이름을 쓰면 모든 요청이 막힌다.
				assertThat(pattern).as("가족 경로의 첫 경로 변수 이름").startsWith("/families/{familyId}");
				for (RequestMethod method : methods.isEmpty() ? Set.of(RequestMethod.GET) : methods) {
					endpoints.add(new Endpoint(HttpMethod.valueOf(method.name()), pattern));
				}
			}
		}
		return endpoints;
	}

	record Endpoint(HttpMethod method, String pattern) {

		/** 가족 ID는 검사할 가족으로, 나머지 경로 변수는 1로 채운다. */
		String uri(long familyId) {
			return PATH_VARIABLE.matcher(this.pattern)
				.replaceAll(match -> match.group(1).equals("familyId") ? Long.toString(familyId) : "1");
		}

	}

}
