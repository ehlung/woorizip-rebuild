package com.woorizip.analysis.api;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.ApiApplication;
import com.woorizip.MutableClock;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.analysis.application.AnalysisJobClaimer;
import com.woorizip.analysis.application.AnalysisJobClaimer.ClaimedJob;
import com.woorizip.analysis.application.LeaseExpiry;
import com.woorizip.answer.api.AnswerTestSupport;
import com.woorizip.family.api.FamilyTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 워커가 분석 작업을 가져가고, lease가 지나면 다시 넘기는 것 (docs/plans/answers.md "PR 4-1"). 워커 대신 테스트가 내부
 * API를 부른다.
 *
 * <p>가져가기는 DB 전체에서 가장 오래 기다린 작업을 준다. 다른 테스트가 남긴 작업이 섞이지 않게 테스트마다 먼저 끝나지
 * 않은 작업을 모두 취소해 둔다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		AnswerTestSupport.class, S3MockConfiguration.class })
class AnalysisJobClaimTest {

	private static final String FIRST_QUESTION = "우리 가족을 동물에 비유하면 각자 무엇일까요? 나는 무엇인가요?";

	@Autowired
	FamilyTestSupport api;

	@Autowired
	AnswerTestSupport uploads;

	@Autowired
	MockMvc mvc;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	MutableClock clock;

	@Autowired
	LeaseExpiry leaseExpiry;

	@Autowired
	PostgreSQLContainer postgres;

	private final HttpClient http = HttpClient.newHttpClient();

	/** 다른 테스트가 남긴 작업이 넘어가거나 만료되지 않게, 끝나지 않은 작업을 모두 취소해 둔다. */
	@BeforeEach
	void cancelOtherJobs() {
		this.jdbc.update("UPDATE analysis_jobs SET status = 'CANCELLED', lease_until = NULL "
				+ "WHERE status IN ('PENDING', 'RUNNING')");
	}

	@Test
	void 워커가_작업을_가져가면_진행_중이_되고_질문과_영상_주소와_올릴_주소를_받는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		AnswerTestSupport.Session session = this.uploads.issue(mom, familyId, 1);
		this.uploads.upload(session, "video/mp4");
		long answerId = answerIdOf(this.uploads.complete(mom, familyId, session.id()));
		long jobId = currentJobOf(answerId);
		Instant now = this.clock.instant();

		String body = claim().andExpect(status().isOk())
			.andExpect(jsonPath("$.jobId").value(jobId))
			.andExpect(jsonPath("$.attempt").value(1))
			.andExpect(jsonPath("$.questionText").value(FIRST_QUESTION))
			.andReturn()
			.getResponse()
			.getContentAsString();

		assertThat(Instant.parse(JsonPath.read(body, "$.leaseUntil"))).isEqualTo(now.plus(Duration.ofMinutes(15)));
		assertThat(job(jobId)).containsEntry("status", "RUNNING").containsEntry("attempt", 1);
		String folder = "families/" + familyId + "/videos/" + session.id() + "/";
		String videoUrl = JsonPath.read(body, "$.videoUrl");
		assertThat(videoUrl).contains(folder + "original.mp4");
		HttpResponse<byte[]> video = this.http.send(HttpRequest.newBuilder(URI.create(videoUrl)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
		assertThat(video.statusCode()).isEqualTo(200);
		// 워커는 받은 주소로 같은 폴더에 썸네일을 올린다. S3Mock은 서명을 검사하지 않으므로 주소의 경로만 확인한다.
		String thumbnailUrl = JsonPath.read(body, "$.thumbnailUploadUrl");
		assertThat(thumbnailUrl).contains(folder + "thumbnail.jpg");
		HttpResponse<String> put = this.http.send(HttpRequest.newBuilder(URI.create(thumbnailUrl))
			.header(HttpHeaders.CONTENT_TYPE, "image/jpeg")
			.PUT(HttpRequest.BodyPublishers.ofString("jpeg"))
			.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(put.statusCode()).as(put.body()).isEqualTo(200);
		assertThat(this.uploads.contentTypeOf(folder + "thumbnail.jpg")).isEqualTo("image/jpeg");
		assertThat((String) JsonPath.read(body, "$.playbackUploadUrl")).contains(folder + "playback.mp4");
	}

	@Test
	void 가져갈_작업이_없으면_기다렸다가_204를_준다() throws Exception {
		long started = System.nanoTime();

		claim().andExpect(status().isNoContent());

		// 테스트 설정의 기다리는 시간은 300ms다(운영은 20초).
		assertThat(Duration.ofNanos(System.nanoTime() - started)).isGreaterThanOrEqualTo(Duration.ofMillis(300));
	}

	@Test
	void 기다리는_동안_작업을_넘길_수_있게_되면_바로_받는다() throws Exception {
		long answerId = newAnswer();
		long jobId = currentJobOf(answerId);
		this.jdbc.update("UPDATE analysis_jobs SET run_after = ? WHERE id = ?",
				Timestamp.from(this.clock.instant().plus(Duration.ofDays(1))), jobId);

		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<String> waiting = pool.submit(() -> claim().andReturn().getResponse().getContentAsString());
			Thread.sleep(100);
			this.jdbc.update("UPDATE analysis_jobs SET run_after = ? WHERE id = ?",
					Timestamp.from(this.clock.instant()), jobId);

			assertThat(((Number) JsonPath.read(waiting.get(), "$.jobId")).longValue()).isEqualTo(jobId);
		}
		finally {
			pool.shutdownNow();
		}
	}

	@Test
	void A05_워커_여럿이_동시에_요청해도_같은_작업을_받지_않는다() throws Exception {
		Set<Long> created = new HashSet<>();
		for (int i = 0; i < 3; i++) {
			created.add(currentJobOf(newAnswer()));
		}

		List<Callable<String>> workers = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			workers.add(() -> {
				var response = claim().andReturn().getResponse();
				return (response.getStatus() == 200) ? response.getContentAsString() : "";
			});
		}
		List<Long> claimed = concurrently(workers).stream()
			.filter(body -> !body.isEmpty())
			.map(body -> ((Number) JsonPath.read(body, "$.jobId")).longValue())
			.toList();

		assertThat(claimed).hasSize(3).doesNotHaveDuplicates();
		assertThat(new HashSet<>(claimed)).isEqualTo(created);
	}

	@Test
	void A04_lease가_지나도록_결과가_없으면_1분_뒤에_다른_워커가_같은_작업을_다시_받는다() throws Exception {
		long answerId = newAnswer();
		long jobId = currentJobOf(answerId);
		claim().andExpect(jsonPath("$.attempt").value(1));

		this.clock.advance(Duration.ofMinutes(15));
		assertThat(this.leaseExpiry.expireDue()).isEqualTo(1);
		assertThat(job(jobId)).containsEntry("status", "PENDING").containsEntry("last_error_kind", "TRANSIENT");
		claim().andExpect(status().isNoContent());

		this.clock.advance(Duration.ofMinutes(1));
		claim().andExpect(status().isOk())
			.andExpect(jsonPath("$.jobId").value(jobId))
			.andExpect(jsonPath("$.attempt").value(2));
		assertThat(analysisStatusOf(answerId)).isEqualTo("ANALYZING");
	}

	@Test
	void lease가_지나지_않은_작업은_그대로_둔다() throws Exception {
		long jobId = currentJobOf(newAnswer());
		claim().andExpect(status().isOk());

		this.clock.advance(Duration.ofMinutes(15).minusSeconds(1));

		assertThat(this.leaseExpiry.expireDue()).isZero();
		assertThat(job(jobId)).containsEntry("status", "RUNNING");
	}

	@Test
	void 네_번째_시도까지_lease가_지나면_실패로_끝나고_답변은_기본값으로_분석_실패가_된다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);
		long jobId = currentJobOf(answerId);

		for (Duration wait : List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15))) {
			claim().andExpect(jsonPath("$.jobId").value(jobId));
			this.clock.advance(Duration.ofMinutes(15));
			this.leaseExpiry.expireDue();
			assertThat(job(jobId)).containsEntry("status", "PENDING");
			this.clock.advance(wait.minusSeconds(1));
			claim().andExpect(status().isNoContent());
			this.clock.advance(Duration.ofSeconds(1));
		}
		claim().andExpect(jsonPath("$.attempt").value(4));
		this.clock.advance(Duration.ofMinutes(15));
		this.leaseExpiry.expireDue();

		assertThat(job(jobId)).containsEntry("status", "FAILED").containsEntry("attempt", 4);
		claim().andExpect(status().isNoContent());
		this.api.get(mom, "/families/" + familyId + "/answers/" + answerId)
			.andExpect(jsonPath("$.analysisStatus").value("ANALYSIS_FAILED"))
			.andExpect(jsonPath("$.title").value(FIRST_QUESTION))
			.andExpect(jsonPath("$.summary").doesNotExist())
			.andExpect(jsonPath("$.thumbnailUrl").doesNotExist());
	}

	@Test
	void 다시_찍기로_취소된_작업은_넘기지_않고_마지막_영상의_작업만_넘긴다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);
		long firstJob = currentJobOf(answerId);
		this.uploads.answer(mom, familyId, 1);
		long lastJob = currentJobOf(answerId);

		claim().andExpect(jsonPath("$.jobId").value(lastJob));
		claim().andExpect(status().isNoContent());
		assertThat(job(firstJob)).containsEntry("status", "CANCELLED");
	}

	@Test
	void 다시_찍기로_취소된_작업은_lease가_지나도_답변을_바꾸지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);
		long firstJob = currentJobOf(answerId);
		claim().andExpect(jsonPath("$.jobId").value(firstJob));
		this.uploads.answer(mom, familyId, 1);

		this.clock.advance(Duration.ofMinutes(15));
		this.leaseExpiry.expireDue();

		assertThat(job(firstJob)).containsEntry("status", "CANCELLED");
		assertThat(analysisStatusOf(answerId)).isEqualTo("ANALYZING");
	}

	/**
	 * 답변 삭제는 답변 행을 바꾼 뒤 작업 행을 지우고, 마지막 시도의 lease 만료는 작업 행을 바꾼 뒤 답변 행을 바꾼다. 같은
	 * 잠금으로 하나씩 처리하지 않으면 서로 기다리다 멈춘다(교착). 테스트에서만 트리거를 걸어 답변 삭제가 답변 행을 바꾼
	 * 직후 1초 멈추게 하고, 그사이에 lease 만료를 돌린다.
	 */
	@Test
	void 답변_삭제와_마지막_시도의_lease_만료가_겹쳐도_둘_다_실패하지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);
		long jobId = currentJobOf(answerId);
		claim().andExpect(jsonPath("$.jobId").value(jobId));
		// 마지막 시도로 만들어, 만료되면 답변까지 분석 실패로 바꾸게 한다.
		this.jdbc.update("UPDATE analysis_jobs SET attempt = 4 WHERE id = ?", jobId);
		this.clock.advance(Duration.ofMinutes(15));

		pauseAfterUpdatingAnswer(answerId);
		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<Integer> deletion = pool.submit(() -> this.api
				.delete(mom, "/families/" + familyId + "/answers/" + answerId)
				.andReturn()
				.getResponse()
				.getStatus());
			waitUntilPaused();

			int expired = this.leaseExpiry.expireDue();

			assertThat(deletion.get()).isEqualTo(204);
			assertThat(expired).isZero();
			assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM analysis_jobs WHERE id = ?", Long.class, jobId))
				.isZero();
		}
		finally {
			pool.shutdownNow();
			this.jdbc.execute("DROP TRIGGER IF EXISTS test_pause_answer_update ON answers");
			this.jdbc.execute("DROP FUNCTION IF EXISTS test_pause_answer_update()");
		}
	}

	@Test
	void A03_작업은_DB에_남아_새로_띄운_서버도_이어서_넘긴다() throws Exception {
		long jobId = currentJobOf(newAnswer());
		// 새로 띄우는 서버는 실제 시계를 쓴다. 테스트 시계가 앞서 있어도 넘길 수 있게 실행 시각을 과거로 둔다.
		this.jdbc.update("UPDATE analysis_jobs SET run_after = now() - interval '1 minute' WHERE id = ?", jobId);

		try (ConfigurableApplicationContext restarted = new SpringApplicationBuilder(ApiApplication.class,
				RestartedServerCredentials.class)
			.profiles("test")
			.properties("server.port=0", "spring.datasource.url=" + this.postgres.getJdbcUrl(),
					"spring.datasource.username=" + this.postgres.getUsername(),
					"spring.datasource.password=" + this.postgres.getPassword())
			.run()) {
			Optional<ClaimedJob> claimed = restarted.getBean(AnalysisJobClaimer.class).claim();

			assertThat(claimed).map(ClaimedJob::jobId).contains(jobId);
		}
		assertThat(job(jobId)).containsEntry("status", "RUNNING").containsEntry("attempt", 1);
	}

	@Test
	void 내부_API는_개발용_워커_인증이_없으면_거부하고_앱의_access_token으로도_부를_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");

		this.mvc.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/claim"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		this.mvc
			.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/claim")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + mom))
			.andExpect(status().isUnauthorized());
		this.mvc
			.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/claim").header("X-Dev-Worker", "false"))
			.andExpect(status().isUnauthorized());
	}

	/** 이 답변 행이 바뀌면 그 트랜잭션을 1초 멈추는 테스트용 트리거. 테스트가 끝나면 지운다. */
	private void pauseAfterUpdatingAnswer(long answerId) {
		this.jdbc.execute("""
				CREATE FUNCTION test_pause_answer_update() RETURNS trigger AS $$
				BEGIN
				    PERFORM pg_sleep(1);
				    RETURN NULL;
				END
				$$ LANGUAGE plpgsql
				""");
		this.jdbc.execute("CREATE TRIGGER test_pause_answer_update AFTER UPDATE ON answers FOR EACH ROW WHEN (OLD.id = "
				+ answerId + ") EXECUTE FUNCTION test_pause_answer_update()");
	}

	/** 어느 연결이 pg_sleep으로 멈출 때까지 기다린다(PostgreSQL 17 문서의 wait event PgSleep). */
	private void waitUntilPaused() throws InterruptedException {
		long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
		while (this.jdbc.queryForObject("SELECT COUNT(*) FROM pg_stat_activity WHERE wait_event = 'PgSleep'",
				Long.class) == 0) {
			if (System.nanoTime() > deadline) {
				throw new AssertionError("답변 삭제가 멈추지 않았다");
			}
			Thread.sleep(10);
		}
	}

	private ResultActions claim() throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/claim").header("X-Dev-Worker", "true"));
	}

	/** 새 가족의 방장이 이번 주 질문에 답한 답변. */
	private long newAnswer() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		return this.uploads.answer(mom, familyId, 1);
	}

	private long currentJobOf(long answerId) {
		return this.jdbc.queryForObject("SELECT current_job_id FROM answers WHERE id = ?", Long.class, answerId);
	}

	private Map<String, Object> job(long jobId) {
		return this.jdbc.queryForMap("SELECT status, attempt, last_error_kind FROM analysis_jobs WHERE id = ?", jobId);
	}

	private String analysisStatusOf(long answerId) {
		return this.jdbc.queryForObject("SELECT analysis_status FROM answers WHERE id = ?", String.class, answerId);
	}

	private static long answerIdOf(ResultActions completed) throws Exception {
		String body = completed.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.answerId")).longValue();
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
