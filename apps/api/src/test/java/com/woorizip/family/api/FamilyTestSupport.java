package com.woorizip.family.api;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.MutableClock;
import com.woorizip.auth.application.AccessTokenIssuer;
import com.woorizip.user.domain.ScreenSize;
import com.woorizip.user.domain.User;
import com.woorizip.user.domain.UserRepository;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * 가족 테스트에서 사용자와 가족을 만들고 요청을 보내는 도구. 테스트 클래스가 {@code @Import}로 등록한다. 컴포넌트 스캔에
 * 걸리면 MockMvc가 없는 다른 테스트 컨텍스트가 실패하므로 {@code @Component}를 붙이지 않는다.
 */
public class FamilyTestSupport {

	private final MockMvc mvc;

	private final UserRepository users;

	private final AccessTokenIssuer tokens;

	private final MutableClock clock;

	FamilyTestSupport(MockMvc mvc, UserRepository users, AccessTokenIssuer tokens, MutableClock clock) {
		this.mvc = mvc;
		this.users = users;
		this.tokens = tokens;
		this.clock = clock;
	}

	/** 가족이 없는 사용자의 access token. 별명은 가입 때 받은 값이다. */
	public String newUser(String nickname) {
		User user = this.users.save(new User(nickname, ScreenSize.MEDIUM, this.clock.instant()));
		return this.tokens.issue(user.getId()).value();
	}

	/** 가족을 만들고 가족 ID를 돌려준다. 방장은 가입 때의 별명으로 들어간다. */
	public long createFamily(String token, String name) throws Exception {
		return createFamilyWith(token, "{\"name\":\"" + name + "\"}");
	}

	/** 가족을 만들고 가족 ID를 돌려준다. 방장이 2주차 질문을 언제 받을지 고른다. */
	public long createFamily(String token, String name, String firstQuestionWeek) throws Exception {
		return createFamilyWith(token, "{\"name\":\"" + name + "\",\"firstQuestionWeek\":\"" + firstQuestionWeek + "\"}");
	}

	private long createFamilyWith(String token, String json) throws Exception {
		String body = post(token, "/families", json)
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.familyId")).longValue();
	}

	/** 초대 코드로 가족에 들어온 새 사용자의 access token. 가입 때의 별명으로 들어간다. */
	public String join(String ownerToken, long familyId, String nickname) throws Exception {
		String token = newUser(nickname);
		post(token, "/family-invites/accept", "{\"inviteCode\":\"" + inviteCodeOf(ownerToken, familyId) + "\"}")
			.andExpect(status().isCreated());
		return token;
	}

	public String inviteCodeOf(String token, long familyId) throws Exception {
		String body = get(token, "/families/" + familyId).andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.inviteCode");
	}

	public long userIdOf(String token) throws Exception {
		String body = get(token, "/me").andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.userId")).longValue();
	}

	public ResultActions get(String token, String path) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	public ResultActions put(String token, String path) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.put(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	public ResultActions delete(String token, String path) throws Exception {
		return this.mvc
			.perform(MockMvcRequestBuilders.delete(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	public ResultActions patch(String token, String path, String json) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.patch(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	public ResultActions post(String token, String path, String json) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.post(path)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

}
