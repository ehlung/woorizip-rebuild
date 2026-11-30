package com.woorizip.family.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import com.woorizip.MutableClock;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.family.domain.Member;
import com.woorizip.family.domain.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** 가족 만들기와 조회, 가족 경로 권한 확인 (ADR 0008, docs/plans/family.md PR 1). A-35를 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class })
class FamilyTest {

	@Autowired
	FamilyTestSupport api;

	@Autowired
	MockMvc mvc;

	@Autowired
	MutableClock clock;

	@Autowired
	MemberRepository members;

	@Autowired
	TransactionTemplate tx;

	@Test
	void 가족이_없으면_내_계정의_가족이_비어_있고_가족을_만들면_생긴다() throws Exception {
		String mom = this.api.newUser("엄마");
		this.api.get(mom, "/me")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("엄마"))
			.andExpect(jsonPath("$.screenSize").value("MEDIUM"))
			.andExpect(jsonPath("$.family").doesNotExist());

		long familyId = this.api.createFamily(mom, "우리집", "엄마");

		this.api.get(mom, "/me")
			.andExpect(jsonPath("$.family.familyId").value(familyId))
			.andExpect(jsonPath("$.family.name").value("우리집"));
	}

	@Test
	void 가족을_만들면_방장이_되고_초대_코드가_생긴다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, " 우리집 ", "엄마");

		this.api.get(mom, "/families/" + familyId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("우리집"))
			.andExpect(jsonPath("$.inviteCode").value(org.hamcrest.Matchers.matchesPattern("^[A-HJKMNP-Z2-9]{8}$")))
			.andExpect(jsonPath("$.createdAt").value(this.clock.instant().toString()));
		this.api.get(mom, "/families/" + familyId + "/members")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].name").value("엄마"))
			.andExpect(jsonPath("$[0].relation").value("엄마"))
			.andExpect(jsonPath("$[0].role").value("OWNER"));
	}

	@Test
	void 이미_가족이_있으면_가족을_또_만들_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		this.api.createFamily(mom, "우리집", "엄마");

		this.api.post(mom, "/families", "{\"name\":\"큰집\",\"relation\":\"엄마\"}")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_IN_FAMILY"));
	}

	@Test
	void 같은_사용자가_동시에_두_번_만들어도_가족은_하나만_생긴다() {
		String mom = this.api.newUser("엄마");
		CountDownLatch start = new CountDownLatch(1);
		List<CompletableFuture<Integer>> requests = List.of("우리집", "큰집").stream().map(name -> CompletableFuture.supplyAsync(() -> {
			try {
				start.await();
				return this.api.post(mom, "/families", "{\"name\":\"" + name + "\",\"relation\":\"엄마\"}")
					.andReturn()
					.getResponse()
					.getStatus();
			}
			catch (Exception ex) {
				throw new IllegalStateException(ex);
			}
		})).toList();
		start.countDown();

		assertThat(requests.stream().map(CompletableFuture::join)).containsExactlyInAnyOrder(201, 409);
	}

	@Test
	void 가족_이름과_호칭은_비어_있거나_20자를_넘으면_안_된다() throws Exception {
		String mom = this.api.newUser("엄마");
		this.api.post(mom, "/families", "{\"name\":\" \",\"relation\":\"엄마\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		this.api.post(mom, "/families", "{\"name\":\"우리집\",\"relation\":\"" + "가".repeat(21) + "\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errors[0].field").value("relation"));
	}

	@Test
	void 다른_가족_구성원과_가족이_없는_사용자는_가족을_조회할_수_없고_없는_가족과_같은_404를_받는다() throws Exception {
		long familyId = this.api.createFamily(this.api.newUser("엄마"), "우리집", "엄마");
		String outsider = this.api.newUser("이웃");
		this.api.createFamily(outsider, "옆집", "아빠");
		String noFamily = this.api.newUser("손님");

		for (String path : List.of("/families/" + familyId, "/families/" + familyId + "/members")) {
			this.api.get(outsider, path).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
			this.api.get(noFamily, path).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		}
		this.api.get(outsider, "/families/999999999").andExpect(status().isNotFound());
		this.api.get(outsider, "/families/abc").andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void A35_가족을_나간_구성원은_그_가족의_리소스에_접근할_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		this.tx.executeWithoutResult(status -> {
			Member member = this.members.findActiveByFamily(familyId).getFirst();
			member.leave(this.clock.instant().plus(Duration.ofMinutes(1)));
		});

		this.api.get(mom, "/families/" + familyId).andExpect(status().isNotFound());
		this.api.get(mom, "/families/" + familyId + "/members").andExpect(status().isNotFound());
		this.api.get(mom, "/me").andExpect(jsonPath("$.family").doesNotExist());
	}

	@Test
	void 로그인하지_않으면_401이다() throws Exception {
		this.mvc.perform(get("/me")).andExpect(status().isUnauthorized());
		this.mvc.perform(get("/families/1")).andExpect(status().isUnauthorized());
	}

}
