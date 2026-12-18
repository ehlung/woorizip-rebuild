package com.woorizip.user.api;

import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.family.api.FamilyTestSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 내 계정의 화면 크기 바꾸기 (ADR 0015, docs/plans/app.md PR 8-1). A-76의 서버 쪽을 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class })
class MyAccountTest {

	@Autowired
	FamilyTestSupport api;

	@Autowired
	MockMvc mvc;

	@Test
	void 화면_크기를_바꾸면_바뀐_계정을_돌려주고_다시_조회해도_그대로다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집");

		this.api.patch(mom, "/me", "{\"screenSize\":\"LARGE\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.screenSize").value("LARGE"))
			.andExpect(jsonPath("$.nickname").value("엄마"))
			.andExpect(jsonPath("$.family.familyId").value(familyId));

		this.api.get(mom, "/me").andExpect(jsonPath("$.screenSize").value("LARGE"));
	}

	@Test
	void 다른_사용자의_화면_크기는_바뀌지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		String dad = this.api.newUser("아빠");

		this.api.patch(mom, "/me", "{\"screenSize\":\"SMALL\"}").andExpect(status().isOk());

		this.api.get(dad, "/me").andExpect(jsonPath("$.screenSize").value("MEDIUM"));
	}

	@ParameterizedTest
	@ValueSource(strings = { "{}", "{\"screenSize\":null}", "{\"screenSize\":\"HUGE\"}", "{\"screenSize\":\"\"}" })
	void 세_단계가_아닌_값은_받지_않는다(String json) throws Exception {
		String mom = this.api.newUser("엄마");

		this.api.patch(mom, "/me", json).andExpect(status().isBadRequest());

		this.api.get(mom, "/me").andExpect(jsonPath("$.screenSize").value("MEDIUM"));
	}

	@Test
	void 로그인하지_않으면_바꿀_수_없다() throws Exception {
		this.mvc
			.perform(patch("/me").contentType(MediaType.APPLICATION_JSON).content("{\"screenSize\":\"LARGE\"}"))
			.andExpect(status().isUnauthorized());
	}

}
