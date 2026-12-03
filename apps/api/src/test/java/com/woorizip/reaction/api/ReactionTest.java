package com.woorizip.reaction.api;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.answer.api.AnswerTestSupport;
import com.woorizip.family.api.FamilyTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 반응 (docs/plans/answers.md "PR 3: 반응"). 답변은 앱처럼 업로드해서 만든다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		AnswerTestSupport.class, S3MockConfiguration.class })
class ReactionTest {

	@Autowired
	FamilyTestSupport api;

	@Autowired
	AnswerTestSupport uploads;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void 가족이_반응을_남기면_상세에_종류마다_누른_사람이_보이고_목록에_반응_수가_보인다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		String son = this.api.join(mom, familyId, "아들");
		long answerId = this.uploads.answer(mom, familyId, 1);

		react(dad, familyId, answerId, "LOVE").andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(4))
			.andExpect(jsonPath("$[0].type").value("LOVE"))
			.andExpect(jsonPath("$[0].count").value(1))
			.andExpect(jsonPath("$[0].mine").value(true))
			.andExpect(jsonPath("$[0].members[0].relation").value("아빠"))
			.andExpect(jsonPath("$[1].type").value("LAUGH"))
			.andExpect(jsonPath("$[1].count").value(0))
			.andExpect(jsonPath("$[2].type").value("TOUCHED"))
			.andExpect(jsonPath("$[3].type").value("CLAP"));
		react(son, familyId, answerId, "LOVE").andExpect(status().isOk());
		react(son, familyId, answerId, "LAUGH").andExpect(status().isOk());
		// 같은 반응을 다시 보내도 하나다.
		react(dad, familyId, answerId, "LOVE").andExpect(status().isOk()).andExpect(jsonPath("$[0].count").value(2));

		detail(dad, familyId, answerId).andExpect(jsonPath("$.reactions[0].count").value(2))
			.andExpect(jsonPath("$.reactions[0].mine").value(true))
			.andExpect(jsonPath("$.reactions[0].members[0].relation").value("아빠"))
			.andExpect(jsonPath("$.reactions[0].members[1].relation").value("아들"))
			.andExpect(jsonPath("$.reactions[1].count").value(1))
			.andExpect(jsonPath("$.reactions[1].mine").value(false));
		detail(mom, familyId, answerId).andExpect(jsonPath("$.reactions[0].mine").value(false));
		this.api.get(son, "/families/" + familyId + "/questions/1/answers")
			.andExpect(jsonPath("$[0].reactionCount").value(3));
	}

	@Test
	void 반응을_취소하고_남긴_적이_없는_반응을_취소해도_성공이다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		long answerId = this.uploads.answer(mom, familyId, 1);
		react(dad, familyId, answerId, "TOUCHED").andExpect(status().isOk());

		unreact(dad, familyId, answerId, "TOUCHED").andExpect(status().isOk())
			.andExpect(jsonPath("$[2].count").value(0))
			.andExpect(jsonPath("$[2].mine").value(false));
		unreact(dad, familyId, answerId, "TOUCHED").andExpect(status().isOk());
		unreact(dad, familyId, answerId, "CLAP").andExpect(status().isOk());
		this.api.get(dad, "/families/" + familyId + "/questions/1/answers")
			.andExpect(jsonPath("$[0].reactionCount").value(0));
	}

	@Test
	void 내_답변에는_반응할_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);

		react(mom, familyId, answerId, "LOVE").andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		unreact(mom, familyId, answerId, "LOVE").andExpect(status().isForbidden());
		assertThat(reactionCount(answerId)).isZero();
	}

	@Test
	void A34_다른_가족의_답변이나_없는_답변에는_반응할_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String neighbor = this.api.newUser("이웃");
		long neighborFamily = this.api.createFamily(neighbor, "옆집", "아빠");
		long neighborAnswer = this.uploads.answer(neighbor, neighborFamily, 1);

		for (long answerId : new long[] { neighborAnswer, Long.MAX_VALUE }) {
			react(mom, familyId, answerId, "LOVE").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
			unreact(mom, familyId, answerId, "LOVE").andExpect(status().isNotFound());
		}
		assertThat(reactionCount(neighborAnswer)).isZero();
	}

	@Test
	void 없는_종류의_반응은_거부한다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		long answerId = this.uploads.answer(mom, familyId, 1);

		react(dad, familyId, answerId, "WOW").andExpect(status().isBadRequest());
		react(dad, familyId, answerId, "love").andExpect(status().isBadRequest());
		assertThat(reactionCount(answerId)).isZero();
	}

	@Test
	void 다시_찍기를_마치면_그_답변의_반응이_지워진다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		long answerId = this.uploads.answer(mom, familyId, 1);
		react(dad, familyId, answerId, "LOVE").andExpect(status().isOk());

		// 다시 찍기 세션을 받는 것만으로는 지우지 않는다.
		AnswerTestSupport.Session retake = this.uploads.issue(mom, familyId, 1);
		assertThat(reactionCount(answerId)).isEqualTo(1);
		this.uploads.upload(retake, "video/mp4");
		this.uploads.complete(mom, familyId, retake.id()).andExpect(status().isOk());

		assertThat(reactionCount(answerId)).isZero();
		detail(dad, familyId, answerId).andExpect(jsonPath("$.reactions[0].count").value(0));
		react(dad, familyId, answerId, "LOVE").andExpect(status().isOk()).andExpect(jsonPath("$[0].count").value(1));
	}

	@Test
	void 답변을_지우면_다른_구성원의_반응도_지워진다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		long answerId = this.uploads.answer(mom, familyId, 1);
		react(dad, familyId, answerId, "LOVE").andExpect(status().isOk());
		react(dad, familyId, answerId, "CLAP").andExpect(status().isOk());

		this.api.delete(mom, "/families/" + familyId + "/answers/" + answerId).andExpect(status().isNoContent());

		assertThat(reactionCount(answerId)).isZero();
		react(dad, familyId, answerId, "LOVE").andExpect(status().isNotFound());
	}

	@Test
	void 같은_반응을_동시에_여러_번_보내도_하나만_남는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		long answerId = this.uploads.answer(mom, familyId, 1);

		List<Callable<Integer>> tasks = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			tasks.add(() -> statusOf(react(dad, familyId, answerId, "LOVE")));
		}

		assertThat(concurrently(tasks)).containsOnly(200);
		assertThat(reactionCount(answerId)).isEqualTo(1);
	}

	/**
	 * 답변 삭제가 반응 행을 지운 뒤 답변 행을 지우기 전에 반응이 들어오는 경우. 그 틈은 짧아서 동시에 보내기만 해서는 매번
	 * 겹치지 않는다. 테스트에서만 트리거를 걸어 삭제가 반응 행을 지운 직후 멈추게 하고, 멈춘 것을 확인한 뒤 반응을 보낸다.
	 * 잠금이 없으면 반응이 그 틈에 들어가 답변 삭제가 외래 키에 막힌다.
	 */
	@Test
	void 답변_삭제가_반응을_지운_뒤_멈춘_사이에_반응을_보내도_삭제가_실패하지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		String son = this.api.join(mom, familyId, "아들");
		long answerId = this.uploads.answer(mom, familyId, 1);
		// 트리거는 지워지는 반응 행마다 돈다. 삭제가 지울 반응을 하나 남겨 둔다.
		react(dad, familyId, answerId, "LOVE").andExpect(status().isOk());

		pauseAfterDeletingReactionsOf(answerId);
		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<Integer> deletion = pool
				.submit(() -> statusOf(this.api.delete(mom, "/families/" + familyId + "/answers/" + answerId)));
			waitUntilPaused();

			int reacted = statusOf(react(son, familyId, answerId, "LOVE"));

			assertThat(deletion.get()).isEqualTo(204);
			assertThat(reacted).isEqualTo(404);
			assertThat(reactionCount(answerId)).isZero();
		}
		finally {
			pool.shutdownNow();
			this.jdbc.execute("DROP TRIGGER IF EXISTS test_pause_reaction_delete ON reactions");
			this.jdbc.execute("DROP FUNCTION IF EXISTS test_pause_reaction_delete()");
		}
	}

	/** 이 답변의 반응 행이 지워지면 그 트랜잭션을 1초 멈추는 테스트용 트리거. 테스트가 끝나면 지운다. */
	private void pauseAfterDeletingReactionsOf(long answerId) {
		this.jdbc.execute("""
				CREATE FUNCTION test_pause_reaction_delete() RETURNS trigger AS $$
				BEGIN
				    PERFORM pg_sleep(1);
				    RETURN NULL;
				END
				$$ LANGUAGE plpgsql
				""");
		this.jdbc.execute("CREATE TRIGGER test_pause_reaction_delete AFTER DELETE ON reactions FOR EACH ROW WHEN (OLD.answer_id = "
				+ answerId + ") EXECUTE FUNCTION test_pause_reaction_delete()");
	}

	/** 어느 연결이 pg_sleep으로 멈출 때까지 기다린다(PostgreSQL 17 문서의 wait event PgSleep). */
	private void waitUntilPaused() throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (this.jdbc.queryForObject("SELECT COUNT(*) FROM pg_stat_activity WHERE wait_event = 'PgSleep'",
				Long.class) == 0) {
			if (System.nanoTime() > deadline) {
				throw new AssertionError("답변 삭제가 멈추지 않았다");
			}
			Thread.sleep(10);
		}
	}

	private ResultActions react(String token, long familyId, long answerId, String type) throws Exception {
		return this.api.put(token, reactionPath(familyId, answerId, type));
	}

	private ResultActions unreact(String token, long familyId, long answerId, String type) throws Exception {
		return this.api.delete(token, reactionPath(familyId, answerId, type));
	}

	private ResultActions detail(String token, long familyId, long answerId) throws Exception {
		return this.api.get(token, "/families/" + familyId + "/answers/" + answerId).andExpect(status().isOk());
	}

	private static String reactionPath(long familyId, long answerId, String type) {
		return "/families/" + familyId + "/answers/" + answerId + "/reactions/" + type;
	}

	private long reactionCount(long answerId) {
		return this.jdbc.queryForObject("SELECT COUNT(*) FROM reactions WHERE answer_id = ?", Long.class, answerId);
	}

	private static int statusOf(ResultActions result) {
		return result.andReturn().getResponse().getStatus();
	}

	private static <T> List<T> concurrently(List<Callable<T>> tasks) throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
		try {
			List<Future<T>> futures = new ArrayList<>();
			for (Callable<T> task : tasks) {
				futures.add(pool.submit(() -> {
					start.await();
					return task.call();
				}));
			}
			start.countDown();
			List<T> results = new ArrayList<>();
			for (Future<T> future : futures) {
				results.add(future.get());
			}
			return results;
		}
		finally {
			pool.shutdownNow();
		}
	}

}
