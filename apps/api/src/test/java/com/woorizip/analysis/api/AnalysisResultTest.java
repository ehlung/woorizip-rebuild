package com.woorizip.analysis.api;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.MutableClock;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.analysis.application.LeaseExpiry;
import com.woorizip.answer.api.AnswerTestSupport;
import com.woorizip.family.api.FamilyTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 워커가 보고한 분석 결과를 받아 반영하는 것 (docs/plans/answers.md "PR 4-2"). 워커 대신 테스트가 내부 API로 작업을
 * 가져가고, 받은 주소로 파일을 올리고, 결과를 보고한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		AnswerTestSupport.class, S3MockConfiguration.class })
class AnalysisResultTest {

	private static final String FIRST_QUESTION = "우리 가족을 동물에 비유하면 각자 무엇일까요? 나는 무엇인가요?";

	private static final String ALL_SUCCEEDED = "SUCCEEDED";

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

	private final HttpClient http = HttpClient.newHttpClient();

	private String mom;

	private long familyId;

	private long answerId;

	/** 다른 테스트가 남긴 작업이 넘어오지 않게 끝나지 않은 작업을 취소하고, 새 가족의 답변을 하나 만든다. */
	@BeforeEach
	void newAnswer() throws Exception {
		this.jdbc.update("UPDATE analysis_jobs SET status = 'CANCELLED', lease_until = NULL "
				+ "WHERE status IN ('PENDING', 'RUNNING')");
		this.mom = this.api.newUser("엄마");
		this.familyId = this.api.createFamily(this.mom, "우리집", "엄마");
		this.answerId = this.uploads.answer(this.mom, this.familyId, 1);
	}

	@Test
	void 모든_단계가_성공하면_답변이_준비되고_결과가_반영된다() throws Exception {
		String job = claim();
		upload(job, "$.thumbnailUploadUrl", "image/jpeg");
		upload(job, "$.playbackUploadUrl", "video/mp4");

		report(jobIdOf(job), report(1, Map.of())).andExpect(status().isNoContent());

		assertThat(jobRow()).containsEntry("status", "SUCCEEDED").containsEntry("prompt_version", "summary-v1");
		assertThat(jobRow().get("model_versions").toString()).contains("\"stt\"").contains("test-stt-1");
		assertThat(answerRow()).containsEntry("analysis_status", "READY")
			.containsEntry("transcript", "엄마는 고양이 같아요")
			.containsEntry("title", "우리집 동물원")
			.containsEntry("summary", "엄마는 고양이, 아빠는 곰");
		detail().andExpect(jsonPath("$.analysisStatus").value("READY"))
			.andExpect(jsonPath("$.title").value("우리집 동물원"))
			.andExpect(jsonPath("$.titleEdited").value(false))
			.andExpect(jsonPath("$.thumbnailUrl").value(org.hamcrest.Matchers.containsString("/thumbnail.jpg")))
			.andExpect(jsonPath("$.videoUrl").value(org.hamcrest.Matchers.containsString("/playback.mp4")));
	}

	@Test
	void 형식이_맞아_TRANSCODE를_건너뛰면_원본을_재생한다() throws Exception {
		String job = claim();
		upload(job, "$.thumbnailUploadUrl", "image/jpeg");

		report(jobIdOf(job), report(1, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isNoContent());

		assertThat(answerRow()).containsEntry("analysis_status", "READY").containsEntry("playback_key", null);
		detail().andExpect(jsonPath("$.videoUrl").value(org.hamcrest.Matchers.containsString("/original.mp4")));
	}

	@Test
	void A13_마지막_시도에서_썸네일만_실패해도_영상은_재생되고_나머지_결과는_반영된다() throws Exception {
		String job = claim();
		// 앞의 세 시도를 모두 일시적 실패로 쓴 마지막 시도로 만든다.
		this.jdbc.update("UPDATE analysis_jobs SET attempt = 4 WHERE id = ?", jobIdOf(job));

		report(jobIdOf(job), report(4, Map.of("TRANSCODE", "SKIPPED", "THUMBNAIL", "FAILED:TRANSIENT")))
			.andExpect(status().isNoContent());

		assertThat(jobRow()).containsEntry("status", "FAILED").containsEntry("last_error_kind", "TRANSIENT");
		String body = detail().andExpect(jsonPath("$.analysisStatus").value("ANALYSIS_FAILED"))
			.andExpect(jsonPath("$.title").value("우리집 동물원"))
			.andExpect(jsonPath("$.summary").value("엄마는 고양이, 아빠는 곰"))
			.andExpect(jsonPath("$.thumbnailUrl").doesNotExist())
			.andReturn()
			.getResponse()
			.getContentAsString();
		HttpResponse<byte[]> video = this.http.send(
				HttpRequest.newBuilder(URI.create(JsonPath.read(body, "$.videoUrl"))).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
		assertThat(video.statusCode()).isEqualTo(200);
	}

	@Test
	void A14_일시적_실패는_결과를_저장하지_않고_다시_넘기며_네_번째_시도에서_끝난다() throws Exception {
		List<Duration> waits = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15));
		for (int attempt = 1; attempt <= 4; attempt++) {
			String job = claim();
			assertThat((int) JsonPath.read(job, "$.attempt")).isEqualTo(attempt);
			upload(job, "$.thumbnailUploadUrl", "image/jpeg");

			report(jobIdOf(job), report(attempt, Map.of("TRANSCODE", "SKIPPED", "SUMMARIZE", "FAILED:TRANSIENT")))
				.andExpect(status().isNoContent());

			if (attempt < 4) {
				// 성공한 단계(받아쓰기, 썸네일)의 결과도 저장하지 않는다.
				assertThat(jobRow()).containsEntry("status", "PENDING").containsEntry("last_error_kind", "TRANSIENT");
				assertThat(answerRow()).containsEntry("analysis_status", "ANALYZING")
					.containsEntry("transcript", null)
					.containsEntry("thumbnail_key", null);
				this.clock.advance(waits.get(attempt - 1).minusSeconds(1));
				claimNothing();
				this.clock.advance(Duration.ofSeconds(1));
			}
		}

		assertThat(jobRow()).containsEntry("status", "FAILED").containsEntry("attempt", 4);
		assertThat(answerRow()).containsEntry("analysis_status", "ANALYSIS_FAILED")
			.containsEntry("transcript", "엄마는 고양이 같아요")
			.containsEntry("title", null);
		assertThat((String) answerRow().get("thumbnail_key")).endsWith("/thumbnail.jpg");
		detail().andExpect(jsonPath("$.title").value(FIRST_QUESTION));
	}

	@Test
	void A15_영구_실패는_다시_시도하지_않고_바로_실패한다() throws Exception {
		String job = claim();

		report(jobIdOf(job), report(1, Map.of("PROBE", "FAILED:PERMANENT", "TRANSCODE", "SKIPPED", "TRANSCRIBE",
				"SKIPPED", "SUMMARIZE", "SKIPPED", "THUMBNAIL", "SKIPPED")))
			.andExpect(status().isNoContent());

		assertThat(jobRow()).containsEntry("status", "FAILED")
			.containsEntry("attempt", 1)
			.containsEntry("last_error_kind", "PERMANENT");
		assertThat(answerRow()).containsEntry("analysis_status", "ANALYSIS_FAILED");
		this.clock.advance(Duration.ofHours(1));
		claimNothing();
	}

	@Test
	void A16_lease가_지난_뒤_지난_시도의_결과는_받지_않고_지금_시도의_결과만_받는다() throws Exception {
		String first = claim();
		this.clock.advance(Duration.ofMinutes(15));
		this.leaseExpiry.expireDue();
		this.clock.advance(Duration.ofMinutes(1));
		String second = claim();
		upload(second, "$.thumbnailUploadUrl", "image/jpeg");

		report(jobIdOf(first), report(1, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ANALYSIS_RESULT_REJECTED"));
		assertThat(answerRow()).containsEntry("analysis_status", "ANALYZING").containsEntry("title", null);

		report(jobIdOf(second), report(2, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isNoContent());
		assertThat(answerRow()).containsEntry("analysis_status", "READY");
		// 이미 끝난 작업에 다시 보고해도 받지 않는다.
		report(jobIdOf(second), report(2, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isConflict());
	}

	@Test
	void lease가_지났어도_만료_처리_전이면_결과를_받는다() throws Exception {
		String job = claim();
		upload(job, "$.thumbnailUploadUrl", "image/jpeg");
		this.clock.advance(Duration.ofMinutes(16));

		report(jobIdOf(job), report(1, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isNoContent());

		assertThat(answerRow()).containsEntry("analysis_status", "READY");
	}

	@Test
	void A17_다시_찍은_답변에_이전_영상의_분석_결과가_반영되지_않는다() throws Exception {
		String old = claim();
		upload(old, "$.thumbnailUploadUrl", "image/jpeg");
		this.uploads.answer(this.mom, this.familyId, 1);

		report(jobIdOf(old), report(1, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isConflict());

		assertThat(answerRow()).containsEntry("analysis_status", "ANALYZING")
			.containsEntry("title", null)
			.containsEntry("thumbnail_key", null);
		assertThat(this.jdbc.queryForObject(
				"SELECT status FROM analysis_jobs WHERE id = (SELECT current_job_id FROM answers WHERE id = ?)",
				String.class, this.answerId))
			.isEqualTo("PENDING");
	}

	@Test
	void 작성자가_직접_고친_제목은_분석_결과로_덮어쓰지_않는다() throws Exception {
		this.mvc
			.perform(MockMvcRequestBuilders.patch("/families/" + this.familyId + "/answers/" + this.answerId)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.mom)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"title\":\"엄마가 지은 제목\"}"))
			.andExpect(status().isOk());
		String job = claim();
		upload(job, "$.thumbnailUploadUrl", "image/jpeg");

		report(jobIdOf(job), report(1, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isNoContent());

		detail().andExpect(jsonPath("$.title").value("엄마가 지은 제목"))
			.andExpect(jsonPath("$.titleEdited").value(true))
			.andExpect(jsonPath("$.summary").value("엄마는 고양이, 아빠는 곰"));
	}

	@Test
	void 썸네일을_성공이라고_보고해도_올린_파일이_없으면_일시적_실패로_본다() throws Exception {
		String job = claim();

		report(jobIdOf(job), report(1, Map.of("TRANSCODE", "SKIPPED"))).andExpect(status().isNoContent());

		assertThat(jobRow()).containsEntry("status", "PENDING").containsEntry("last_error_kind", "TRANSIENT");
		assertThat((String) jobRow().get("last_error")).contains("THUMBNAIL");
		assertThat(answerRow()).containsEntry("analysis_status", "ANALYZING").containsEntry("title", null);
	}

	@Test
	void 다시_찍으면_받아쓰기와_재생용_영상도_비운다() throws Exception {
		String job = claim();
		upload(job, "$.thumbnailUploadUrl", "image/jpeg");
		upload(job, "$.playbackUploadUrl", "video/mp4");
		report(jobIdOf(job), report(1, Map.of())).andExpect(status().isNoContent());

		this.uploads.answer(this.mom, this.familyId, 1);

		assertThat(answerRow()).containsEntry("analysis_status", "ANALYZING")
			.containsEntry("transcript", null)
			.containsEntry("playback_key", null);
		detail().andExpect(jsonPath("$.videoUrl").value(org.hamcrest.Matchers.containsString("/original.mp4")));
	}

	@Test
	void 보고_형식이_맞지_않으면_400이고_작업은_그대로다() throws Exception {
		long jobId = jobIdOf(claim());

		report(jobId, "{\"attempt\":1,\"stages\":{\"PROBE\":{\"status\":\"SUCCEEDED\"}}}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		report(jobId, report(1, Map.of("TRANSCODE", "SKIPPED")).replace("\"title\":\"우리집 동물원\"", "\"title\":\" \""))
			.andExpect(status().isBadRequest());
		report(jobId, report(1, Map.of("PROBE", "SKIPPED"))).andExpect(status().isBadRequest());
		report(jobId, report(1, Map.of()).replace("\"THUMBNAIL\"", "\"EMBED\"")).andExpect(status().isBadRequest());

		assertThat(jobRow()).containsEntry("status", "RUNNING");
	}

	@Test
	void 없는_작업은_404이고_워커_인증이_없으면_401이다() throws Exception {
		report(Long.MAX_VALUE, report(1, Map.of())).andExpect(status().isNotFound());
		this.mvc
			.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/1/result")
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + this.mom)
				.contentType(MediaType.APPLICATION_JSON)
				.content(report(1, Map.of())))
			.andExpect(status().isUnauthorized());
	}

	/**
	 * 답변 삭제는 답변 행을 바꾼 뒤 작업 행을 지우고, 결과 반영은 작업 행을 바꾼 뒤 답변 행을 바꾼다. 테스트에서만 트리거를
	 * 걸어 답변 삭제가 답변 행을 바꾼 직후 1초 멈추게 하고, 그사이에 결과를 보고한다.
	 */
	@Test
	void 답변_삭제와_결과_보고가_겹쳐도_삭제는_성공하고_결과는_404로_버려진다() throws Exception {
		String job = claim();
		upload(job, "$.thumbnailUploadUrl", "image/jpeg");

		this.jdbc.execute("""
				CREATE FUNCTION test_pause_answer_update() RETURNS trigger AS $$
				BEGIN
				    PERFORM pg_sleep(1);
				    RETURN NULL;
				END
				$$ LANGUAGE plpgsql
				""");
		this.jdbc.execute("CREATE TRIGGER test_pause_answer_update AFTER UPDATE ON answers FOR EACH ROW WHEN (OLD.id = "
				+ this.answerId + ") EXECUTE FUNCTION test_pause_answer_update()");
		ExecutorService pool = Executors.newSingleThreadExecutor();
		try {
			Future<Integer> deletion = pool.submit(() -> this.api
				.delete(this.mom, "/families/" + this.familyId + "/answers/" + this.answerId)
				.andReturn()
				.getResponse()
				.getStatus());
			waitUntilPaused();

			int reported = report(jobIdOf(job), report(1, Map.of("TRANSCODE", "SKIPPED"))).andReturn()
				.getResponse()
				.getStatus();

			assertThat(deletion.get()).isEqualTo(204);
			assertThat(reported).isEqualTo(404);
		}
		finally {
			pool.shutdownNow();
			this.jdbc.execute("DROP TRIGGER IF EXISTS test_pause_answer_update ON answers");
			this.jdbc.execute("DROP FUNCTION IF EXISTS test_pause_answer_update()");
		}
	}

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

	/**
	 * 결과 보고 본문. 단계는 모두 성공으로 두고 {@code overrides}로 바꾼다. 값은 {@code SUCCEEDED}, {@code SKIPPED},
	 * {@code FAILED:TRANSIENT}, {@code FAILED:PERMANENT}다.
	 */
	private static String report(int attempt, Map<String, String> overrides) {
		StringBuilder stages = new StringBuilder();
		for (String stage : List.of("PROBE", "TRANSCODE", "TRANSCRIBE", "SUMMARIZE", "THUMBNAIL")) {
			String value = overrides.getOrDefault(stage, ALL_SUCCEEDED);
			if (!stages.isEmpty()) {
				stages.append(',');
			}
			if (value.startsWith("FAILED:")) {
				stages.append("\"" + stage + "\":{\"status\":\"FAILED\",\"errorKind\":\"" + value.substring(7)
						+ "\",\"error\":\"테스트가 낸 실패\"}");
			}
			else {
				stages.append("\"" + stage + "\":{\"status\":\"" + value + "\"}");
			}
		}
		return "{\"attempt\":" + attempt + ",\"stages\":{" + stages + "},"
				+ "\"transcript\":\"엄마는 고양이 같아요\",\"title\":\"우리집 동물원\",\"summary\":\"엄마는 고양이, 아빠는 곰\","
				+ "\"modelVersions\":{\"stt\":\"test-stt-1\",\"summary\":\"test-llm-1\"},\"promptVersion\":\"summary-v1\"}";
	}

	private ResultActions report(long jobId, String body) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/" + jobId + "/result")
			.header("X-Dev-Worker", "true")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private String claim() throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/claim").header("X-Dev-Worker", "true"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private void claimNothing() throws Exception {
		this.mvc.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/claim").header("X-Dev-Worker", "true"))
			.andExpect(status().isNoContent());
	}

	/** 워커처럼 받은 주소로 파일을 올린다. */
	private void upload(String job, String urlPath, String contentType) throws Exception {
		HttpResponse<String> response = this.http.send(HttpRequest.newBuilder(URI.create(JsonPath.read(job, urlPath)))
			.header(HttpHeaders.CONTENT_TYPE, contentType)
			.PUT(HttpRequest.BodyPublishers.ofString("file"))
			.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
	}

	private ResultActions detail() throws Exception {
		return this.api.get(this.mom, "/families/" + this.familyId + "/answers/" + this.answerId)
			.andExpect(status().isOk());
	}

	private static long jobIdOf(String job) {
		return ((Number) JsonPath.read(job, "$.jobId")).longValue();
	}

	private Map<String, Object> jobRow() {
		return this.jdbc.queryForMap("SELECT status, attempt, last_error_kind, last_error, model_versions, prompt_version "
				+ "FROM analysis_jobs WHERE id = (SELECT current_job_id FROM answers WHERE id = ?)", this.answerId);
	}

	private Map<String, Object> answerRow() {
		return this.jdbc.queryForMap("SELECT analysis_status, transcript, title, summary, thumbnail_key, playback_key "
				+ "FROM answers WHERE id = ?", this.answerId);
	}

}
