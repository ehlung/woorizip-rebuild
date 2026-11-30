package com.woorizip.family.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.woorizip.MutableClock;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.family.domain.InviteCodeFailureRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;

/** 초대 코드로 가족 확인과 참여, 20명 제한, 틀린 초대 코드 입력 제한 (docs/plans/family.md PR 2). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class })
class FamilyInviteTest {

	/** 초대 코드 모양이지만 어떤 가족의 코드도 아닌 값. 무작위 코드와 겹칠 확률은 약 8,529억 분의 1이다. */
	private static final String UNKNOWN_CODE = "ZZZZZZZZ";

	@Autowired
	FamilyTestSupport api;

	@Autowired
	MutableClock clock;

	@Autowired
	InviteCodeFailureRepository failures;

	@Test
	void 초대_코드로_가족을_확인하고_들어가면_구성원이_된다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String code = this.api.inviteCodeOf(mom, familyId);
		String daughter = this.api.newUser("지은");

		// 소문자, 공백, 하이픈이 섞여도 같은 코드로 본다.
		String typed = " " + code.substring(0, 4).toLowerCase() + "-" + code.substring(4) + " ";
		lookup(daughter, typed).andExpect(status().isOk())
			.andExpect(jsonPath("$.familyName").value("우리집"))
			.andExpect(jsonPath("$.ownerName").value("엄마"))
			.andExpect(jsonPath("$.memberCount").value(1));
		accept(daughter, code, "딸").andExpect(status().isCreated())
			.andExpect(jsonPath("$.familyId").value(familyId));

		this.api.get(daughter, "/families/" + familyId + "/members")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[1].name").value("지은"))
			.andExpect(jsonPath("$[1].relation").value("딸"))
			.andExpect(jsonPath("$[1].role").value("MEMBER"));
		this.api.get(daughter, "/me").andExpect(jsonPath("$.family.familyId").value(familyId));
	}

	@Test
	void 틀린_코드를_1시간에_10번_넣으면_1시간이_지날_때까지_맞는_코드도_막힌다() throws Exception {
		String mom = this.api.newUser("엄마");
		String code = this.api.inviteCodeOf(mom, this.api.createFamily(mom, "우리집", "엄마"));
		String guesser = this.api.newUser("손님");
		for (int i = 0; i < 5; i++) {
			lookup(guesser, UNKNOWN_CODE).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("INVITE_CODE_INVALID"));
			accept(guesser, UNKNOWN_CODE, "딸").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("INVITE_CODE_INVALID"));
		}

		lookup(guesser, code).andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("INVITE_CODE_LOCKED"))
			.andExpect(header().string(HttpHeaders.RETRY_AFTER, "3600"));
		accept(guesser, code, "딸").andExpect(jsonPath("$.code").value("INVITE_CODE_LOCKED"));

		this.clock.advance(Duration.ofMinutes(59));
		lookup(guesser, code).andExpect(header().string(HttpHeaders.RETRY_AFTER, "60"));

		this.clock.advance(Duration.ofMinutes(1));
		lookup(guesser, code).andExpect(status().isOk());
	}

	@Test
	void 한_시간이_지난_틀린_입력_기록은_새로_틀릴_때_지운다() throws Exception {
		String guesser = this.api.newUser("손님");
		long userId = this.api.userIdOf(guesser);
		for (int i = 0; i < 3; i++) {
			lookup(guesser, UNKNOWN_CODE);
		}

		this.clock.advance(Duration.ofMinutes(61));
		lookup(guesser, UNKNOWN_CODE);

		assertThat(this.failures.findByUserIdAndCreatedAtAfterOrderByCreatedAtAsc(userId, Instant.EPOCH)).hasSize(1);
	}

	@Test
	void 초대_코드_모양이_아니면_틀렸다고_답하지만_횟수에는_넣지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		String code = this.api.inviteCodeOf(mom, this.api.createFamily(mom, "우리집", "엄마"));
		String grandma = this.api.newUser("할머니");
		for (int i = 0; i < 11; i++) {
			// 0과 O는 초대 코드에 쓰지 않는 글자다.
			lookup(grandma, "O0O0O0O0").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("INVITE_CODE_INVALID"));
		}

		lookup(grandma, code).andExpect(status().isOk());
	}

	@Test
	void 다른_사용자의_틀린_입력은_내_횟수에_들어가지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		String code = this.api.inviteCodeOf(mom, this.api.createFamily(mom, "우리집", "엄마"));
		String guesser = this.api.newUser("손님");
		for (int i = 0; i < 10; i++) {
			lookup(guesser, UNKNOWN_CODE);
		}

		lookup(this.api.newUser("아빠"), code).andExpect(status().isOk());
	}

	@Test
	void 이미_가족이_있으면_다른_가족에_들어갈_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		String code = this.api.inviteCodeOf(mom, this.api.createFamily(mom, "우리집", "엄마"));
		String neighbor = this.api.newUser("이웃");
		this.api.createFamily(neighbor, "옆집", "아빠");

		accept(neighbor, code, "아빠").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_IN_FAMILY"));
	}

	@Test
	void 한_가족은_20명까지다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "대가족", "엄마");
		String code = this.api.inviteCodeOf(mom, familyId);
		for (int i = 0; i < 19; i++) {
			accept(this.api.newUser("가족" + i), code, "가족").andExpect(status().isCreated());
		}

		accept(this.api.newUser("스물한번째"), code, "가족").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("FAMILY_FULL"));
		this.api.get(mom, "/families/" + familyId + "/members").andExpect(jsonPath("$.length()").value(20));
	}

	@Test
	void 여러_사람이_동시에_남은_자리에_들어와도_20명을_넘지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "대가족", "엄마");
		String code = this.api.inviteCodeOf(mom, familyId);
		for (int i = 0; i < 14; i++) {
			accept(this.api.newUser("가족" + i), code, "가족").andExpect(status().isCreated());
		}
		// 15명인 가족의 남은 5자리에 10명이 동시에 들어온다.
		List<String> contenders = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			contenders.add(this.api.newUser("새가족" + i));
		}
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(contenders.size());
		try {
			List<Future<Integer>> requests = new ArrayList<>();
			for (String token : contenders) {
				requests.add(pool.submit(() -> {
					start.await();
					return accept(token, code, "가족").andReturn().getResponse().getStatus();
				}));
			}
			start.countDown();
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> request : requests) {
				statuses.add(request.get());
			}

			assertThat(statuses).filteredOn(result -> result == 201).hasSize(5);
			assertThat(statuses).filteredOn(result -> result == 409).hasSize(5);
		}
		finally {
			pool.shutdownNow();
		}
		this.api.get(mom, "/families/" + familyId + "/members").andExpect(jsonPath("$.length()").value(20));
	}

	private ResultActions lookup(String token, String code) throws Exception {
		return this.api.post(token, "/family-invites/lookup", "{\"inviteCode\":\"" + code + "\"}");
	}

	private ResultActions accept(String token, String code, String relation) throws Exception {
		return this.api.post(token, "/family-invites/accept",
				"{\"inviteCode\":\"" + code + "\",\"relation\":\"" + relation + "\"}");
	}

}
