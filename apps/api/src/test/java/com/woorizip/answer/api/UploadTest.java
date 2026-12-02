package com.woorizip.answer.api;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.MutableClock;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.family.api.FamilyTestSupport;
import com.woorizip.infra.storage.StorageProperties;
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
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 영상 답변 업로드 (docs/plans/answers.md "PR 1: 업로드"). 앱처럼 발급받은 폼으로 S3Mock에 올리고 완료를 알린다.
 *
 * <p>S3Mock은 업로드 조건을 검사하지 않으므로, 조건과 만료는 개발용 버킷 테스트(A-08, A-09)가 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		S3MockConfiguration.class })
class UploadTest {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	private static final byte[] VIDEO = "fake mp4 bytes".getBytes(StandardCharsets.UTF_8);

	@Autowired
	FamilyTestSupport api;

	@Autowired
	MockMvc mvc;

	@Autowired
	MutableClock clock;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	S3Client s3;

	@Autowired
	StorageProperties storage;

	private final HttpClient http = HttpClient.newHttpClient();

	@Test
	void A02_세션을_받아_올리고_완료하면_답변이_분석_중으로_저장되고_작업이_대기한다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");

		Session session = issue(mom, familyId, 1);
		assertThat(session.retake()).isFalse();
		assertThat(session.field("key")).isEqualTo("uploads/" + familyId + "/" + session.id() + ".mp4");
		assertThat(session.field("Content-Type")).isEqualTo("video/mp4");
		assertThat(session.fieldNames()).containsExactly("Content-Type", "key", "x-amz-algorithm", "x-amz-credential",
				"x-amz-date", "policy", "x-amz-signature");

		upload(session, "video/mp4");
		complete(mom, familyId, session.id()).andExpect(status().isOk())
			.andExpect(jsonPath("$.weekNumber").value(1))
			.andExpect(jsonPath("$.analysisStatus").value("ANALYZING"));

		Map<String, Object> answer = onlyAnswer(familyId);
		String videoKey = "videos/" + familyId + "/" + session.id() + ".mp4";
		assertThat(answer).containsEntry("analysis_status", "ANALYZING").containsEntry("video_key", videoKey);
		List<Map<String, Object>> jobs = jobs(familyId);
		assertThat(jobs).hasSize(1);
		assertThat(jobs.get(0)).containsEntry("status", "PENDING")
			.containsEntry("attempt", 0)
			.containsEntry("video_key", videoKey)
			.containsEntry("id", answer.get("current_job_id"));
		assertThat(contentTypeOf(videoKey)).isEqualTo("video/mp4");
	}

	@Test
	void A07_로그인하지_않았거나_가족이_아니면_세션을_받을_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String neighbor = this.api.newUser("이웃");
		this.api.createFamily(neighbor, "옆집", "아빠");
		Session session = issue(mom, familyId, 1);
		upload(session, "video/mp4");

		this.mvc
			.perform(MockMvcRequestBuilders.post("/families/" + familyId + "/upload-sessions")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"weekNumber\":1}"))
			.andExpect(status().isUnauthorized());
		this.api.post(neighbor, "/families/" + familyId + "/upload-sessions", "{\"weekNumber\":1}")
			.andExpect(status().isNotFound());
		complete(neighbor, familyId, session.id()).andExpect(status().isNotFound());
		assertThat(answers(familyId)).isEmpty();
	}

	@Test
	void 같은_가족의_다른_구성원은_내_세션으로_완료를_알릴_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.newUser("아빠");
		this.api.post(dad, "/family-invites/accept", "{\"inviteCode\":\"" + this.api.inviteCodeOf(mom, familyId)
				+ "\",\"relation\":\"아빠\"}")
			.andExpect(status().isCreated());
		Session session = issue(mom, familyId, 1);
		upload(session, "video/mp4");

		complete(dad, familyId, session.id()).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		assertThat(answers(familyId)).isEmpty();
	}

	@Test
	void 이번_주가_아닌_주차로는_세션을_받을_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");

		this.api.post(mom, "/families/" + familyId + "/upload-sessions", "{\"weekNumber\":2}")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("QUESTION_NOT_CURRENT"));
		this.api.post(mom, "/families/" + familyId + "/upload-sessions", "{}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void 올리기_전에_완료를_알리면_거부하고_올린_뒤에_같은_세션으로_다시_알리면_받는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		Session session = issue(mom, familyId, 1);

		complete(mom, familyId, session.id()).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("UPLOAD_NOT_COMPLETED"));
		assertThat(answers(familyId)).isEmpty();

		upload(session, "video/mp4");
		complete(mom, familyId, session.id()).andExpect(status().isOk());
		assertThat(answers(familyId)).hasSize(1);
	}

	@Test
	void mp4가_아닌_파일이_올라와_있으면_답변을_만들지_않는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		Session session = issue(mom, familyId, 1);
		// 실제 S3는 업로드 조건으로 막는다(A-08). 조건을 검사하지 않는 S3Mock으로 서버의 두 번째 확인을 본다.
		upload(session, "image/png");

		complete(mom, familyId, session.id()).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("UPLOAD_INVALID"));
		assertThat(answers(familyId)).isEmpty();
	}

	@Test
	void 완료_알림은_발급_후_1일까지_받는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		Session first = issue(mom, familyId, 1);
		Session second = issue(mom, familyId, 1);
		upload(first, "video/mp4");
		upload(second, "video/mp4");

		// 업로드 주소(15분)가 지난 뒤에도, 올린 파일이 있으면 앱을 다시 열어 완료를 알릴 수 있다(ADR 0003).
		this.clock.advance(Duration.ofHours(23));
		complete(mom, familyId, first.id()).andExpect(status().isOk());

		this.clock.advance(Duration.ofHours(1));
		complete(mom, familyId, second.id()).andExpect(status().isGone())
			.andExpect(jsonPath("$.code").value("UPLOAD_SESSION_EXPIRED"));
	}

	@Test
	void A10_같은_세션으로_완료를_여러_번_알려도_답변과_분석_작업은_하나다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		Session session = issue(mom, familyId, 1);
		upload(session, "video/mp4");

		Number first = JsonPath.read(complete(mom, familyId, session.id()).andReturn().getResponse().getContentAsString(),
				"$.answerId");
		complete(mom, familyId, session.id()).andExpect(status().isOk())
			.andExpect(jsonPath("$.answerId").value(first.longValue()));

		assertThat(answers(familyId)).hasSize(1);
		assertThat(jobs(familyId)).hasSize(1);
	}

	@Test
	void A10_같은_세션의_완료_알림이_동시에_와도_답변과_분석_작업은_하나다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		Session session = issue(mom, familyId, 1);
		upload(session, "video/mp4");

		List<Integer> statuses = concurrently(10, () -> complete(mom, familyId, session.id()).andReturn()
			.getResponse()
			.getStatus());

		assertThat(statuses).containsOnly(200);
		assertThat(answers(familyId)).hasSize(1);
		assertThat(jobs(familyId)).hasSize(1);
	}

	@Test
	void A20_다시_찍으면_영상이_바뀌고_이전_작업은_취소되며_이전_영상은_지워진다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		Session first = issue(mom, familyId, 1);
		upload(first, "video/mp4");
		long answerId = ((Number) JsonPath
			.read(complete(mom, familyId, first.id()).andReturn().getResponse().getContentAsString(), "$.answerId"))
			.longValue();

		Session retake = issue(mom, familyId, 1);
		assertThat(retake.retake()).isTrue();
		upload(retake, "video/mp4");
		complete(mom, familyId, retake.id()).andExpect(status().isOk())
			.andExpect(jsonPath("$.answerId").value(answerId))
			.andExpect(jsonPath("$.analysisStatus").value("ANALYZING"));

		String oldVideo = "videos/" + familyId + "/" + first.id() + ".mp4";
		String newVideo = "videos/" + familyId + "/" + retake.id() + ".mp4";
		Map<String, Object> answer = onlyAnswer(familyId);
		assertThat(answer).containsEntry("video_key", newVideo);
		List<Map<String, Object>> jobs = jobs(familyId);
		assertThat(jobs).extracting(job -> job.get("status")).containsExactly("CANCELLED", "PENDING");
		assertThat(jobs.get(1)).containsEntry("video_key", newVideo).containsEntry("id", answer.get("current_job_id"));
		assertThat(contentTypeOf(newVideo)).isEqualTo("video/mp4");
		assertThat(contentTypeOf(oldVideo)).isNull();
	}

	@Test
	void A21_답변_하나에_하루_21번째_다시_찍기는_거부되고_한국_시간_0시가_지나면_다시_된다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		// 첫 답변을 올리기 전의 세션은 다시 찍기가 아니라 세지 않는다.
		for (int i = 0; i < 21; i++) {
			assertThat(issue(mom, familyId, 1).retake()).isFalse();
		}
		Session first = issue(mom, familyId, 1);
		upload(first, "video/mp4");
		complete(mom, familyId, first.id()).andExpect(status().isOk());

		for (int i = 0; i < 20; i++) {
			assertThat(issue(mom, familyId, 1).retake()).isTrue();
		}
		this.api.post(mom, "/families/" + familyId + "/upload-sessions", "{\"weekNumber\":1}")
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("RETAKE_LIMIT_EXCEEDED"))
			.andExpect(header().exists(HttpHeaders.RETRY_AFTER));

		LocalDate today = LocalDate.ofInstant(this.clock.instant(), SEOUL);
		this.clock.advanceTo(today.plusDays(1).atStartOfDay(SEOUL).toInstant());
		assertThat(issue(mom, familyId, 1).retake()).isTrue();
	}

	private Session issue(String token, long familyId, int weekNumber) throws Exception {
		String body = this.api
			.post(token, "/families/" + familyId + "/upload-sessions", "{\"weekNumber\":" + weekNumber + "}")
			.andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		List<Map<String, String>> fields = JsonPath.read(body, "$.upload.fields");
		return new Session(UUID.fromString(JsonPath.read(body, "$.sessionId")), JsonPath.read(body, "$.retake"),
				JsonPath.read(body, "$.upload.url"), fields);
	}

	private ResultActions complete(String token, long familyId, UUID sessionId) throws Exception {
		return this.api.post(token, "/families/" + familyId + "/upload-sessions/" + sessionId + "/complete", "");
	}

	/** 앱처럼 받은 필드를 순서대로 넣고 파일을 마지막에 넣어 보낸다. */
	private void upload(Session session, String contentType) throws Exception {
		String boundary = "----woorizip" + UUID.randomUUID();
		ByteArrayOutputStream body = new ByteArrayOutputStream();
		for (Map<String, String> field : session.fields()) {
			String value = field.get("name").equals("Content-Type") ? contentType : field.get("value");
			write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + field.get("name")
					+ "\"\r\n\r\n" + value + "\r\n");
		}
		write(body, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"answer.mp4\"\r\n"
				+ "Content-Type: " + contentType + "\r\n\r\n");
		body.write(VIDEO);
		write(body, "\r\n--" + boundary + "--\r\n");
		HttpResponse<String> response = this.http.send(HttpRequest.newBuilder(URI.create(session.url()))
			.header("Content-Type", "multipart/form-data; boundary=" + boundary)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
			.build(), HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).as(response.body()).isBetween(200, 299);
	}

	private static void write(ByteArrayOutputStream out, String text) {
		out.writeBytes(text.getBytes(StandardCharsets.UTF_8));
	}

	/** 버킷에 있는 파일의 형식. 없으면 null이다. */
	private String contentTypeOf(String key) {
		try {
			return this.s3.headObject(request -> request.bucket(this.storage.bucket()).key(key)).contentType();
		}
		catch (NoSuchKeyException ex) {
			return null;
		}
		catch (S3Exception ex) {
			if (ex.statusCode() == 404) {
				return null;
			}
			throw ex;
		}
	}

	private List<Map<String, Object>> answers(long familyId) {
		return this.jdbc.queryForList(
				"SELECT id, video_key, analysis_status, current_job_id FROM answers WHERE family_id = ?", familyId);
	}

	private Map<String, Object> onlyAnswer(long familyId) {
		List<Map<String, Object>> answers = answers(familyId);
		assertThat(answers).hasSize(1);
		return answers.get(0);
	}

	private List<Map<String, Object>> jobs(long familyId) {
		return this.jdbc.queryForList(
				"SELECT id, status, attempt, video_key FROM analysis_jobs WHERE family_id = ? ORDER BY id", familyId);
	}

	private static <T> List<T> concurrently(int count, Callable<T> task) throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(count);
		try {
			List<Future<T>> futures = new ArrayList<>();
			for (int i = 0; i < count; i++) {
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

	record Session(UUID id, boolean retake, String url, List<Map<String, String>> fields) {

		String field(String name) {
			return this.fields.stream()
				.filter(field -> field.get("name").equals(name))
				.map(field -> field.get("value"))
				.findFirst()
				.orElseThrow();
		}

		List<String> fieldNames() {
			return this.fields.stream().map(field -> field.get("name")).toList();
		}

	}

}
