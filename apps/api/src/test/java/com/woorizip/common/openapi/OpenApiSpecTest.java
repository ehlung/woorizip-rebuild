package com.woorizip.common.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.woorizip.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 서버 코드에서 OpenAPI 명세를 만들어 {@code packages/api-client/openapi.json}에 쓴다 (ADR 0006).
 *
 * <p>앱용 클라이언트는 이 파일로 생성한다. CI는 테스트 뒤에 이 파일과 생성된 클라이언트가 커밋된 것과
 * 같은지 확인한다. 서버 API를 바꾸고 클라이언트를 다시 생성하지 않으면 병합할 수 없다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OpenApiSpecTest {

	/** Gradle은 테스트를 apps/api에서 실행한다. */
	static final Path SPEC_FILE = Path.of("../../packages/api-client/openapi.json");

	@Autowired
	MockMvc mvc;

	@Test
	void 명세를_파일로_쓴다() throws Exception {
		String spec = this.mvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);

		assertThat(spec).contains("\"openapi\"").contains("\"bearer\"");
		// 오류 응답 형식과 오류 코드 목록이 명세에 들어가야 앱이 code를 타입으로 쓸 수 있다.
		assertThat(spec).contains("\"ApiProblem\"").contains("\"EMAIL_CODE_EXPIRED\"").contains("\"default\"");
		Files.writeString(SPEC_FILE, spec.endsWith("\n") ? spec : spec + "\n", StandardCharsets.UTF_8);
	}

	/**
	 * 응답 필드는 모두 필수로 적고, 비어 있을 수 있는 필드(응답 레코드의 {@code @Nullable})만 null을 허용한다. 앱용
	 * 클라이언트의 응답 타입이 선택 필드투성이가 되지 않게 하려는 것이다(docs/plans/app.md PR 1-2).
	 */
	@Test
	void 응답_필드는_필수이고_비어_있을_수_있는_필드만_null을_허용한다() throws Exception {
		String schemas = "$.components.schemas.";
		this.mvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath(schemas + "TokenResponse.required", containsInAnyOrder("userId", "accessToken",
					"accessTokenExpiresAt", "refreshToken", "refreshTokenExpiresAt")))
			.andExpect(jsonPath(schemas + "AnswerCard.required", hasItems("title", "summary", "thumbnailUrl")))
			.andExpect(jsonPath(schemas + "AnswerCard.properties.title.type").value("string"))
			.andExpect(jsonPath(schemas + "AnswerCard.properties.summary.type", containsInAnyOrder("string", "null")))
			.andExpect(jsonPath(schemas + "MyAccount.properties.family.oneOf[*].type", hasItem("null")))
			// 요청 스키마는 검증 주석으로, 오류 응답은 null인 필드를 빼고 보내므로 따로 정한 필수 목록을 그대로 둔다.
			.andExpect(jsonPath(schemas + "EditRequest.required").doesNotExist())
			.andExpect(jsonPath(schemas + "ApiProblem.required", containsInAnyOrder("status", "code")));
	}

	/**
	 * 가입과 비밀번호 재설정의 코드 요청(202)은 같은 응답으로 코드의 만료 시각과 남은 초를 필수로, null 없이 준다. 만료
	 * 시각의 형식은 다른 만료 시각(accessTokenExpiresAt)과 같다. 앱의 코드 입력 화면이 남은 시간을 보여 준다
	 * (docs/plans/auth.md 정한 것 2026-12-12).
	 */
	@Test
	void 코드_요청_응답은_만료_시각과_남은_초를_필수로_준다() throws Exception {
		String schemas = "$.components.schemas.";
		this.mvc.perform(get("/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.paths['/auth/signup/email-code'].post.responses['202'].content.*.schema['$ref']",
					contains("#/components/schemas/EmailCodeResponse")))
			.andExpect(jsonPath(
					"$.paths['/auth/password-reset/email-code'].post.responses['202'].content.*.schema['$ref']",
					contains("#/components/schemas/EmailCodeResponse")))
			.andExpect(jsonPath(schemas + "EmailCodeResponse.required",
					containsInAnyOrder("expiresAt", "expiresInSeconds")))
			.andExpect(jsonPath(schemas + "EmailCodeResponse.properties.expiresAt.type").value("string"))
			.andExpect(jsonPath(schemas + "EmailCodeResponse.properties.expiresAt.format").value("date-time"))
			.andExpect(jsonPath(schemas + "EmailCodeResponse.properties.expiresInSeconds.type").value("integer"))
			.andExpect(jsonPath(schemas + "TokenResponse.properties.accessTokenExpiresAt.format").value("date-time"));
	}

}
