package com.woorizip.user.api;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.MutableClock;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.answer.api.AnswerTestSupport;
import com.woorizip.auth.domain.UserIdentity;
import com.woorizip.auth.domain.UserIdentityRepository;
import com.woorizip.family.api.FamilyTestSupport;
import com.woorizip.user.domain.ScreenSize;
import com.woorizip.user.domain.User;
import com.woorizip.user.domain.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 회원 탈퇴 (docs/plans/account-deletion.md). A-43, A-63~A-66, A-68을 확인한다. DB 행은 요청에서 바로 지우고, S3
 * 파일은 삭제 작업이 지운다. 테스트는 스케줄을 끄고 삭제 작업을 직접 돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		AnswerTestSupport.class, S3MockConfiguration.class })
class AccountDeletionTest {

	private static final String PASSWORD = "우리 가족 사랑해";

	@Autowired
	MockMvc mvc;

	@Autowired
	FamilyTestSupport api;

	@Autowired
	AnswerTestSupport uploads;

	@Autowired
	MutableClock clock;

	@Autowired
	UserRepository users;

	@Autowired
	UserIdentityRepository identities;

	@Autowired
	PasswordEncoder passwordEncoder;

	@Autowired
	TransactionTemplate tx;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void 확인_정보에_지워질_답변_수와_넘겨받을_구성원과_가족_공간_삭제_여부가_있다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		String dad = this.api.join(mom.token(), familyId, "아빠");
		this.api.join(mom.token(), familyId, "아들");
		this.uploads.answer(mom.token(), familyId, 1);

		preview(mom.token()).andExpect(jsonPath("$.answerCount").value(1))
			.andExpect(jsonPath("$.nextOwnerNickname").value("아빠"))
			.andExpect(jsonPath("$.deletesFamily").value(false));
		preview(dad).andExpect(jsonPath("$.answerCount").value(0))
			.andExpect(jsonPath("$.nextOwnerNickname").doesNotExist())
			.andExpect(jsonPath("$.deletesFamily").value(false));

		Account alone = signUp("혼자");
		this.api.createFamily(alone.token(), "혼자집");
		preview(alone.token()).andExpect(jsonPath("$.nextOwnerNickname").doesNotExist())
			.andExpect(jsonPath("$.deletesFamily").value(true));

		Account noFamily = signUp("아직");
		preview(noFamily.token()).andExpect(jsonPath("$.answerCount").value(0))
			.andExpect(jsonPath("$.nextOwnerNickname").doesNotExist())
			.andExpect(jsonPath("$.deletesFamily").value(false));
	}

	@Test
	void A63_비밀번호가_틀리면_탈퇴되지_않고_틀린_횟수를_로그인과_함께_센다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		this.uploads.answer(mom.token(), familyId, 1);

		delete(mom.token(), "틀린 비밀번호").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("PASSWORD_INCORRECT"));

		this.api.get(mom.token(), "/me").andExpect(status().isOk());
		this.api.get(mom.token(), "/families/" + familyId + "/questions/1/answers")
			.andExpect(jsonPath("$.length()").value(1));

		// 로그인과 같이 다섯 번째로 틀리면 잠긴다. 잠긴 동안에는 맞는 비밀번호도 받지 않고, 로그인도 막힌다.
		for (int i = 0; i < 4; i++) {
			delete(mom.token(), "틀린 비밀번호").andExpect(status().isBadRequest());
		}
		delete(mom.token(), PASSWORD).andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("LOGIN_LOCKED"))
			.andExpect(header().exists("Retry-After"));
		login(mom.email(), PASSWORD).andExpect(status().isTooManyRequests());

		this.clock.advance(Duration.ofSeconds(31));
		delete(mom.token(), PASSWORD).andExpect(status().isNoContent());
	}

	@Test
	void A43_A64_탈퇴하면_refresh_token이_거부되고_남은_access_token으로는_가족_API와_내_계정을_쓸_수_없다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		String dad = this.api.join(mom.token(), familyId, "아빠");
		String inviteCode = this.api.inviteCodeOf(dad, familyId);

		delete(mom.token(), PASSWORD).andExpect(status().isNoContent());

		this.mvc
			.perform(post("/auth/token/refresh").contentType(MediaType.APPLICATION_JSON)
				.content("{\"refreshToken\":\"" + mom.refreshToken() + "\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("REFRESH_TOKEN_INVALID"));
		// 가족 API는 구성원 확인에서 막힌다(ADR 0008). 다른 가족의 경로와 똑같이 404다.
		this.api.get(mom.token(), "/families/" + familyId).andExpect(status().isNotFound());
		this.api.get(mom.token(), "/families/" + familyId + "/questions").andExpect(status().isNotFound());
		// 가족 경로 밖의 API는 계정이 없으면 401이다. 앱은 토큰을 다시 받으려다 로그인 화면으로 간다.
		this.api.get(mom.token(), "/me").andExpect(status().isUnauthorized());
		preview(mom.token()).andExpect(status().isUnauthorized());
		delete(mom.token(), PASSWORD).andExpect(status().isUnauthorized());
		this.api.post(mom.token(), "/families", "{\"name\":\"새집\"}").andExpect(status().isUnauthorized());
		this.api.post(mom.token(), "/family-invites/lookup", "{\"inviteCode\":\"" + inviteCode + "\"}")
			.andExpect(status().isUnauthorized());
		this.api.post(mom.token(), "/family-invites/lookup", "{\"inviteCode\":\"WRONGCDE\"}")
			.andExpect(status().isUnauthorized());
		this.api.post(mom.token(), "/family-invites/accept", "{\"inviteCode\":\"" + inviteCode + "\"}")
			.andExpect(status().isUnauthorized());
	}

	@Test
	void A65_탈퇴하면_내_답변과_반응과_알림이_가족에게서_바로_사라진다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		String dad = this.api.join(mom.token(), familyId, "아빠");
		registerDevice(mom.token(), familyId);
		registerDevice(dad, familyId);
		long momAnswer = this.uploads.answer(mom.token(), familyId, 1);
		long dadAnswer = this.uploads.answer(dad, familyId, 1);
		react(dad, familyId, momAnswer, "LOVE").andExpect(status().isOk());
		react(mom.token(), familyId, dadAnswer, "LAUGH").andExpect(status().isOk());
		long momMemberId = memberIdOf(mom);
		// 이미 보낸 알림도 지운다. 문구에 엄마의 별명이 들어 있다.
		this.jdbc.update("UPDATE push_deliveries SET status = 'SENT', finished_at = ? WHERE cause_key = ?",
				java.sql.Timestamp.from(this.clock.instant()), "answer:" + momAnswer + ":posted");
		assertThat(count("SELECT COUNT(*) FROM push_deliveries WHERE cause_key LIKE ?", "answer:" + momAnswer + ":%"))
			.isPositive();

		delete(mom.token(), PASSWORD).andExpect(status().isNoContent());

		this.api.get(dad, "/families/" + familyId + "/questions/1/answers")
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].answerId").value(dadAnswer))
			.andExpect(jsonPath("$[0].reactionCount").value(0));
		this.api.get(dad, "/families/" + familyId + "/questions").andExpect(jsonPath("$[0].answerCount").value(1));
		this.api.get(dad, "/families/" + familyId + "/answers/" + momAnswer).andExpect(status().isNotFound());
		this.api.get(dad, "/families/" + familyId + "/members")
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].nickname").value("아빠"));

		assertThat(count("SELECT COUNT(*) FROM answers WHERE member_id = ?", momMemberId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM analysis_jobs WHERE answer_id = ?", momAnswer)).isZero();
		assertThat(count("SELECT COUNT(*) FROM upload_sessions WHERE member_id = ?", momMemberId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM reactions WHERE member_id = ? OR answer_id = ?", momMemberId,
				momAnswer))
			.isZero();
		assertThat(count("SELECT COUNT(*) FROM push_devices WHERE member_id = ?", momMemberId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM push_deliveries WHERE cause_key LIKE ?", "answer:" + momAnswer + ":%"))
			.isZero();
		assertThat(count("SELECT COUNT(*) FROM members WHERE id = ?", momMemberId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM users WHERE id = ?", mom.userId())).isZero();
		// 아빠의 답변에 관한 알림과 아빠의 기기는 그대로다.
		assertThat(count("SELECT COUNT(*) FROM push_deliveries WHERE cause_key LIKE ?", "answer:" + dadAnswer + ":%"))
			.isZero();
		assertThat(count("SELECT COUNT(*) FROM push_devices d JOIN members m ON m.id = d.member_id "
				+ "WHERE m.family_id = ?", familyId))
			.isEqualTo(1);
	}

	@Test
	void A68_방장이_탈퇴하면_가장_먼저_들어온_구성원이_방장이_되고_마지막_구성원이_탈퇴하면_가족_공간이_지워진다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		Account dad = signUp("아빠");
		acceptInvite(dad, mom.token(), familyId);
		this.clock.advance(Duration.ofSeconds(1));
		String son = this.api.join(mom.token(), familyId, "아들");
		String inviteCode = this.api.inviteCodeOf(son, familyId);

		delete(mom.token(), PASSWORD).andExpect(status().isNoContent());

		this.api.get(son, "/families/" + familyId + "/members")
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].nickname").value("아빠"))
			.andExpect(jsonPath("$[0].role").value("OWNER"))
			.andExpect(jsonPath("$[1].nickname").value("아들"))
			.andExpect(jsonPath("$[1].role").value("MEMBER"));

		// 마지막 구성원만 남은 가족에서 그 구성원이 탈퇴하면 가족 공간이 지워진다.
		Account alone = signUp("혼자");
		long aloneFamilyId = this.api.createFamily(alone.token(), "혼자집");
		this.uploads.answer(alone.token(), aloneFamilyId, 1);
		String aloneInviteCode = this.api.inviteCodeOf(alone.token(), aloneFamilyId);

		delete(alone.token(), PASSWORD).andExpect(status().isNoContent());

		assertThat(count("SELECT COUNT(*) FROM families WHERE id = ?", aloneFamilyId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM family_questions WHERE family_id = ?", aloneFamilyId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM members WHERE family_id = ?", aloneFamilyId)).isZero();
		String stranger = this.api.newUser("손님");
		this.api.post(stranger, "/family-invites/lookup", "{\"inviteCode\":\"" + aloneInviteCode + "\"}")
			.andExpect(status().isNotFound());
		// 다른 가족은 그대로다.
		this.api.post(stranger, "/family-invites/lookup", "{\"inviteCode\":\"" + inviteCode + "\"}")
			.andExpect(status().isOk());
	}

	@Test
	void A66_탈퇴하면_내_영상과_업로드_파일을_삭제_작업이_지우고_늦게_올라온_파일도_지운다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		this.api.join(mom.token(), familyId, "아빠");
		AnswerTestSupport.Session first = this.uploads.issue(mom.token(), familyId, 1);
		this.uploads.upload(first, "video/mp4");
		this.uploads.complete(mom.token(), familyId, first.id()).andExpect(status().isOk());
		String folder = folderOf(familyId, first.id());
		this.uploads.put(folder + "playback.mp4", "video/mp4");
		this.uploads.put(folder + "thumbnail.jpg", "image/jpeg");
		// 다시 찍어 올렸지만 완료를 알리기 전에 탈퇴한 영상.
		AnswerTestSupport.Session retake = this.uploads.issue(mom.token(), familyId, 1);
		this.uploads.upload(retake, "video/mp4");
		Instant deletedAt = this.clock.instant();

		delete(mom.token(), PASSWORD).andExpect(status().isNoContent());

		String retakeFolder = folderOf(familyId, retake.id());
		Instant again = deletedAt.plus(Duration.ofMinutes(16));
		assertThat(this.uploads.deletionsOf(folder)).containsExactly(deletedAt, again);
		assertThat(this.uploads.deletionsOf(retakeFolder)).containsExactly(deletedAt, again);
		assertThat(this.uploads.deletionsOf(uploadKeyOf(familyId, first.id()))).containsExactly(deletedAt, again);
		assertThat(this.uploads.deletionsOf(uploadKeyOf(familyId, retake.id()))).containsExactly(deletedAt, again);
		assertThat(this.uploads.contentTypeOf(folder + "original.mp4")).isEqualTo("video/mp4");

		this.uploads.runDeletions();

		assertThat(this.uploads.contentTypeOf(folder + "original.mp4")).isNull();
		assertThat(this.uploads.contentTypeOf(folder + "playback.mp4")).isNull();
		assertThat(this.uploads.contentTypeOf(folder + "thumbnail.jpg")).isNull();
		assertThat(this.uploads.contentTypeOf(uploadKeyOf(familyId, first.id()))).isNull();
		assertThat(this.uploads.contentTypeOf(uploadKeyOf(familyId, retake.id()))).isNull();

		// 분석 중이던 워커가 lease 안에 늦게 올린 썸네일과, 다른 기기의 완료 확인이 늦게 복사한 영상도 두 번째 실행이
		// 지운다.
		this.uploads.put(folder + "thumbnail.jpg", "image/jpeg");
		this.uploads.put(retakeFolder + "original.mp4", "video/mp4");
		this.clock.advanceTo(again);
		this.uploads.runDeletions();

		assertThat(this.uploads.contentTypeOf(folder + "thumbnail.jpg")).isNull();
		assertThat(this.uploads.contentTypeOf(retakeFolder + "original.mp4")).isNull();
		assertThat(this.uploads.deletionsOf(folder)).isEmpty();
	}

	@Test
	void 탈퇴하면_이메일로_남은_기록이_지워지고_같은_이메일로_다시_가입할_수_있다() throws Exception {
		Account mom = signUp("엄마");
		this.jdbc.update("INSERT INTO user_consents (user_id, kind, version, agreed_at) VALUES (?, 'TERMS_OF_SERVICE', "
				+ "'2026-11-26', now())", mom.userId());
		requestSignupCode(mom.email()).andExpect(status().is2xxSuccessful());
		login(mom.email(), "틀린 비밀번호").andExpect(status().isUnauthorized());
		assertThat(count("SELECT COUNT(*) FROM email_codes WHERE email = ?", mom.email())).isPositive();
		assertThat(count("SELECT COUNT(*) FROM mail_jobs WHERE recipient = ?", mom.email())).isPositive();

		delete(mom.token(), PASSWORD).andExpect(status().isNoContent());

		assertThat(count("SELECT COUNT(*) FROM user_identities WHERE subject = ?", mom.email())).isZero();
		assertThat(count("SELECT COUNT(*) FROM user_consents WHERE user_id = ?", mom.userId())).isZero();
		assertThat(count("SELECT COUNT(*) FROM refresh_tokens WHERE user_id = ?", mom.userId())).isZero();
		assertThat(count("SELECT COUNT(*) FROM email_codes WHERE email = ?", mom.email())).isZero();
		assertThat(count("SELECT COUNT(*) FROM mail_jobs WHERE recipient = ?", mom.email())).isZero();
		assertThat(count("SELECT COUNT(*) FROM login_failures WHERE email = ?", mom.email())).isZero();

		// 가입된 이메일이면 "이미 가입된 계정" 메일이 가는데, 이제는 가입 코드 메일이 간다.
		requestSignupCode(mom.email()).andExpect(status().is2xxSuccessful());
		assertThat(this.jdbc.queryForList("SELECT kind FROM mail_jobs WHERE recipient = ?", String.class, mom.email()))
			.containsExactly("SIGNUP_CODE");
	}

	@Test
	void 가족이_없는_사용자도_탈퇴할_수_있다() throws Exception {
		Account user = signUp("아직");

		delete(user.token(), PASSWORD).andExpect(status().isNoContent());

		assertThat(count("SELECT COUNT(*) FROM users WHERE id = ?", user.userId())).isZero();
	}

	@Test
	void 탈퇴한_사용자의_답변을_분석하던_워커의_결과는_받지_않는다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		long answerId = this.uploads.answer(mom.token(), familyId, 1);
		long jobId = this.jdbc.queryForObject("SELECT id FROM analysis_jobs WHERE answer_id = ?", Long.class, answerId);
		// 워커가 작업을 가져간 상태로 만든다.
		this.jdbc.update("UPDATE analysis_jobs SET status = 'RUNNING', attempt = 1, lease_until = ? WHERE id = ?",
				java.sql.Timestamp.from(this.clock.instant().plus(Duration.ofMinutes(15))), jobId);

		delete(mom.token(), PASSWORD).andExpect(status().isNoContent());

		this.mvc
			.perform(post("/internal/analysis-jobs/" + jobId + "/result").header("X-Dev-Worker", "true")
				.contentType(MediaType.APPLICATION_JSON)
				.content(report()))
			.andExpect(status().isNotFound());
	}

	/**
	 * 마지막 두 구성원이 동시에 탈퇴해도 가족 공간이 남지 않는다. 테스트에서만 트리거를 걸어 아빠의 탈퇴가 구성원 행을
	 * 지운 직후 멈추게 하고, 그사이 엄마가 탈퇴한다. 가족 행을 잠그지 않으면 엄마는 아직 커밋되지 않은 아빠를 남은
	 * 구성원으로 보고 방장을 넘기려 해서, 구성원이 없는 가족이 남는다.
	 */
	@Test
	void 마지막_두_구성원이_동시에_탈퇴해도_가족_공간이_지워진다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		Account dad = signUp("아빠");
		acceptInvite(dad, mom.token(), familyId);
		long dadMemberId = memberIdOf(dad);

		pauseAfterDeleting("members", "OLD.id = " + dadMemberId);
		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<Integer> dadDeletion = pool.submit(() -> statusOf(delete(dad.token(), PASSWORD)));
			waitUntilPaused();

			int momDeletion = statusOf(delete(mom.token(), PASSWORD));

			assertThat(dadDeletion.get()).isEqualTo(204);
			assertThat(momDeletion).isEqualTo(204);
			assertThat(count("SELECT COUNT(*) FROM families WHERE id = ?", familyId)).isZero();
			assertThat(count("SELECT COUNT(*) FROM members WHERE family_id = ?", familyId)).isZero();
		}
		finally {
			pool.shutdownNow();
			dropPause("members");
		}
	}

	/**
	 * 다른 구성원이 내 답변에 반응을 남기는 도중에 탈퇴해도 탈퇴가 실패하지 않는다. 트리거로 탈퇴가 반응 행을 지운 직후
	 * 멈추게 하고, 그사이 아들이 반응을 보낸다. 답변 잠금이 없으면 반응이 그 틈에 들어가 답변 삭제가 외래 키에 막힌다.
	 */
	@Test
	void 내_답변에_반응이_들어오는_도중에_탈퇴해도_탈퇴가_실패하지_않는다() throws Exception {
		Account mom = signUp("엄마");
		long familyId = this.api.createFamily(mom.token(), "우리집");
		String dad = this.api.join(mom.token(), familyId, "아빠");
		String son = this.api.join(mom.token(), familyId, "아들");
		long answerId = this.uploads.answer(mom.token(), familyId, 1);
		// 트리거는 지워지는 반응 행마다 돈다. 탈퇴가 지울 반응을 하나 남겨 둔다.
		react(dad, familyId, answerId, "LOVE").andExpect(status().isOk());

		pauseAfterDeleting("reactions", "OLD.answer_id = " + answerId);
		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<Integer> deletion = pool.submit(() -> statusOf(delete(mom.token(), PASSWORD)));
			waitUntilPaused();

			int reacted = statusOf(react(son, familyId, answerId, "LOVE"));

			assertThat(deletion.get()).isEqualTo(204);
			assertThat(reacted).isEqualTo(404);
			assertThat(count("SELECT COUNT(*) FROM reactions WHERE answer_id = ?", answerId)).isZero();
		}
		finally {
			pool.shutdownNow();
			dropPause("reactions");
		}
	}

	/**
	 * 탈퇴하는 도중에 다른 기기에서 화면 크기를 바꿔도 오류가 나지 않는다. 트리거로 탈퇴가 로그인 수단을 지운 직후 멈추게
	 * 하고, 그사이 화면 크기를 바꾼다. 계정을 읽고 나서 저장하면 저장할 때 행이 없어 500이 된다.
	 */
	@Test
	void 탈퇴하는_도중에_화면_크기를_바꾸면_로그인이_필요하다고_답한다() throws Exception {
		Account mom = signUp("엄마");

		pauseAfterDeleting("user_identities", "OLD.user_id = " + mom.userId());
		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<Integer> deletion = pool.submit(() -> statusOf(delete(mom.token(), PASSWORD)));
			waitUntilPaused();

			int changed = statusOf(this.api.patch(mom.token(), "/me", "{\"screenSize\":\"LARGE\"}"));

			assertThat(deletion.get()).isEqualTo(204);
			assertThat(changed).isEqualTo(401);
		}
		finally {
			pool.shutdownNow();
			dropPause("user_identities");
		}
	}

	/** 이메일과 비밀번호로 로그인할 수 있는 사용자를 만들고 로그인한다. */
	private Account signUp(String nickname) throws Exception {
		String email = "deletion-" + UUID.randomUUID() + "@example.com";
		long userId = this.tx.execute(status -> {
			User user = this.users.save(new User(nickname, ScreenSize.MEDIUM, this.clock.instant()));
			this.identities.save(UserIdentity.email(user, email, this.passwordEncoder.encode(PASSWORD)));
			return user.getId();
		});
		String body = login(email, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return new Account(userId, email, JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
	}

	private void acceptInvite(Account account, String ownerToken, long familyId) throws Exception {
		this.api
			.post(account.token(), "/family-invites/accept",
					"{\"inviteCode\":\"" + this.api.inviteCodeOf(ownerToken, familyId) + "\"}")
			.andExpect(status().isCreated());
	}

	private ResultActions login(String email, String password) throws Exception {
		return this.mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
	}

	private ResultActions requestSignupCode(String email) throws Exception {
		return this.mvc.perform(post("/auth/signup/email-code").contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\"}"));
	}

	private ResultActions preview(String token) throws Exception {
		return this.api.get(token, "/me/account-deletion");
	}

	private ResultActions delete(String token, String password) throws Exception {
		return this.api.post(token, "/me/account-deletion", "{\"password\":\"" + password + "\"}");
	}

	private ResultActions react(String token, long familyId, long answerId, String type) throws Exception {
		return this.api.put(token, "/families/" + familyId + "/answers/" + answerId + "/reactions/" + type);
	}

	private void registerDevice(String token, long familyId) throws Exception {
		String pushToken = "ExponentPushToken[" + UUID.randomUUID().toString().replace("-", "") + "]";
		this.api.post(token, "/families/" + familyId + "/push-devices", "{\"token\":\"" + pushToken + "\"}")
			.andExpect(status().isNoContent());
	}

	private long memberIdOf(Account account) {
		return this.jdbc.queryForObject("SELECT id FROM members WHERE user_id = ? AND status = 'ACTIVE'", Long.class,
				account.userId());
	}

	private long count(String sql, Object... args) {
		return this.jdbc.queryForObject(sql, Long.class, args);
	}

	/** 이 표의 조건에 맞는 행이 지워지면 그 트랜잭션을 1초 멈추는 테스트용 트리거. 테스트가 끝나면 지운다. */
	private void pauseAfterDeleting(String table, String condition) {
		this.jdbc.execute("""
				CREATE FUNCTION test_pause_account_deletion() RETURNS trigger AS $$
				BEGIN
				    PERFORM pg_sleep(1);
				    RETURN NULL;
				END
				$$ LANGUAGE plpgsql
				""");
		this.jdbc.execute("CREATE TRIGGER test_pause_account_deletion AFTER DELETE ON " + table
				+ " FOR EACH ROW WHEN (" + condition + ") EXECUTE FUNCTION test_pause_account_deletion()");
	}

	private void dropPause(String table) {
		this.jdbc.execute("DROP TRIGGER IF EXISTS test_pause_account_deletion ON " + table);
		this.jdbc.execute("DROP FUNCTION IF EXISTS test_pause_account_deletion()");
	}

	/** 어느 연결이 pg_sleep으로 멈출 때까지 기다린다(PostgreSQL 17 문서의 wait event PgSleep). */
	private void waitUntilPaused() throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (count("SELECT COUNT(*) FROM pg_stat_activity WHERE wait_event = 'PgSleep'") == 0) {
			if (System.nanoTime() > deadline) {
				throw new AssertionError("탈퇴가 멈추지 않았다");
			}
			Thread.sleep(10);
		}
	}

	private static int statusOf(ResultActions result) {
		return result.andReturn().getResponse().getStatus();
	}

	private static String folderOf(long familyId, UUID sessionId) {
		return "families/" + familyId + "/videos/" + sessionId + "/";
	}

	private static String uploadKeyOf(long familyId, UUID sessionId) {
		return "uploads/" + familyId + "/" + sessionId + ".mp4";
	}

	/** 재생용 영상만 건너뛰고 모두 성공한 결과 보고. 형식은 AnalysisResultTest와 같다. */
	private static String report() {
		return "{\"attempt\":1,\"stages\":{\"PROBE\":{\"status\":\"SUCCEEDED\"},\"TRANSCODE\":{\"status\":\"SKIPPED\"},"
				+ "\"TRANSCRIBE\":{\"status\":\"SUCCEEDED\"},\"SUMMARIZE\":{\"status\":\"SUCCEEDED\"},"
				+ "\"THUMBNAIL\":{\"status\":\"SUCCEEDED\"}},\"transcript\":\"엄마는 고양이 같아요\","
				+ "\"title\":\"우리집 동물원\",\"summary\":\"엄마는 고양이, 아빠는 곰\","
				+ "\"modelVersions\":{\"stt\":\"test-stt-1\",\"summary\":\"test-llm-1\"},\"promptVersion\":\"summary-v1\"}";
	}

	private record Account(long userId, String email, String token, String refreshToken) {
	}

}
