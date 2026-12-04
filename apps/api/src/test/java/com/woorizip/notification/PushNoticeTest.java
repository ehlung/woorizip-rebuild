package com.woorizip.notification;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.MutableClock;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.analysis.application.LeaseExpiry;
import com.woorizip.answer.api.AnswerTestSupport;
import com.woorizip.family.api.FamilyTestSupport;
import com.woorizip.infra.push.FakePushGateway;
import com.woorizip.infra.push.PushMessage;
import com.woorizip.notification.application.PushDispatcher;
import com.woorizip.question.application.QuestionAssigner;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 0단계 알림 네 가지 (docs/plans/push.md "PR 2"). 원인은 앱처럼 API로 만들고, 분석 결과는 워커 대신 테스트가 내부
 * API로 보고한다. 발송은 가짜 발송으로 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		AnswerTestSupport.class, S3MockConfiguration.class })
class PushNoticeTest {

	private static final String FIRST_QUESTION = "우리 가족을 동물에 비유하면 각자 무엇일까요? 나는 무엇인가요?";

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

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
	PushDispatcher dispatcher;

	@Autowired
	FakePushGateway gateway;

	@Autowired
	LeaseExpiry leaseExpiry;

	@Autowired
	QuestionAssigner assigner;

	private final HttpClient http = HttpClient.newHttpClient();

	private String mom;

	private String dad;

	private String son;

	private long familyId;

	private String momPhone;

	private String dadPhone;

	private String sonPhone;

	/** 엄마, 아빠, 아들이 있는 가족을 만들고 저마다 기기를 등록한다. 다른 테스트의 알림과 분석 작업은 비운다. */
	@BeforeEach
	void family() throws Exception {
		this.jdbc.update("DELETE FROM push_deliveries");
		this.jdbc.update("UPDATE analysis_jobs SET status = 'CANCELLED', lease_until = NULL "
				+ "WHERE status IN ('PENDING', 'RUNNING')");
		this.gateway.reset();
		this.mom = this.api.newUser("엄마");
		this.familyId = this.api.createFamily(this.mom, "우리집");
		this.dad = this.api.join(this.mom, this.familyId, "아빠");
		this.son = this.api.join(this.mom, this.familyId, "아들");
		this.momPhone = register(this.mom);
		this.dadPhone = register(this.dad);
		this.sonPhone = register(this.son);
	}

	@Test
	void 처음_답변을_올리면_작성자를_뺀_가족에게_호칭으로_바로_알린다() throws Exception {
		long answerId = this.uploads.answer(this.mom, this.familyId, 1);
		this.uploads.answer(this.son, this.familyId, 1);

		this.dispatcher.dispatchDue();

		assertThat(this.gateway.sentTo(this.dadPhone)).extracting(PushMessage::title)
			.containsExactlyInAnyOrder("엄마가 답변을 올렸어요", "아들이 답변을 올렸어요");
		assertThat(this.gateway.sentTo(this.momPhone)).extracting(PushMessage::title)
			.containsExactly("아들이 답변을 올렸어요");
		assertThat(this.gateway.sentTo(this.sonPhone)).extracting(PushMessage::title)
			.containsExactly("엄마가 답변을 올렸어요");
		PushMessage fromMom = this.gateway.sentTo(this.sonPhone).get(0);
		assertThat(fromMom.body()).isEqualTo(FIRST_QUESTION);
		assertThat(fromMom.data()).containsEntry("screen", "answer")
			.containsEntry("familyId", String.valueOf(this.familyId))
			.containsEntry("answerId", String.valueOf(answerId));
	}

	@Test
	void 다시_찍으면_10분_뒤_알리고_그사이_또_다시_찍으면_마지막_것만_간다() throws Exception {
		this.uploads.answer(this.mom, this.familyId, 1);
		this.dispatcher.dispatchDue();
		this.gateway.reset();

		this.uploads.answer(this.mom, this.familyId, 1);
		this.clock.advance(Duration.ofMinutes(5));
		this.uploads.answer(this.mom, this.familyId, 1);
		this.clock.advance(Duration.ofMinutes(10).minusSeconds(1));
		this.dispatcher.dispatchDue();
		assertThat(this.gateway.sentTo(this.dadPhone)).isEmpty();

		this.clock.advance(Duration.ofSeconds(1));
		this.dispatcher.dispatchDue();
		assertThat(this.gateway.sentTo(this.dadPhone)).extracting(PushMessage::title)
			.containsExactly("엄마가 답변을 다시 찍었어요");
		assertThat(this.gateway.sentTo(this.sonPhone)).hasSize(1);
		assertThat(this.gateway.sentTo(this.momPhone)).isEmpty();

		// 하루에 몇 번이든 같은 규칙으로 알린다.
		this.clock.advance(Duration.ofHours(1));
		this.uploads.answer(this.mom, this.familyId, 1);
		this.clock.advance(Duration.ofMinutes(10));
		this.dispatcher.dispatchDue();
		assertThat(this.gateway.sentTo(this.dadPhone)).hasSize(2);
	}

	@Test
	void 분석이_모두_끝나면_작성자에게만_AI가_만든_제목과_함께_알린다() throws Exception {
		long answerId = this.uploads.answer(this.mom, this.familyId, 1);
		this.dispatcher.dispatchDue();
		this.gateway.reset();
		String job = claim();
		uploadThumbnail(job);

		report(job, "{\"status\":\"SKIPPED\"}", "{\"status\":\"SUCCEEDED\"}");
		this.dispatcher.dispatchDue();

		assertThat(this.gateway.sentTo(this.momPhone)).singleElement().satisfies(message -> {
			assertThat(message.title()).isEqualTo("AI 정리가 끝났어요");
			assertThat(message.body()).isEqualTo("우리집 동물원");
			assertThat(message.data()).containsEntry("answerId", String.valueOf(answerId));
		});
		assertThat(this.gateway.sentTo(this.dadPhone)).isEmpty();
	}

	@Test
	void A19_분석이_끝내_실패하면_작성자에게_알린다() throws Exception {
		this.uploads.answer(this.mom, this.familyId, 1);
		this.dispatcher.dispatchDue();
		this.gateway.reset();
		String job = claim();

		report(job, "{\"status\":\"SKIPPED\"}", "{\"status\":\"FAILED\",\"errorKind\":\"PERMANENT\"}");
		this.dispatcher.dispatchDue();

		assertThat(this.gateway.sentTo(this.momPhone)).singleElement().satisfies(message -> {
			assertThat(message.title()).isEqualTo("AI 정리가 안 됐어요");
			assertThat(message.body()).isEqualTo("제목과 요약을 직접 적어 주세요");
		});
		assertThat(this.gateway.sentTo(this.dadPhone)).isEmpty();
	}

	@Test
	void A19_네_번째_시도의_lease가_지나_실패해도_작성자에게_알린다() throws Exception {
		this.uploads.answer(this.mom, this.familyId, 1);
		this.dispatcher.dispatchDue();
		this.gateway.reset();
		String job = claim();
		this.jdbc.update("UPDATE analysis_jobs SET attempt = 4 WHERE id = ?", jobIdOf(job));

		this.clock.advance(Duration.ofMinutes(15));
		this.leaseExpiry.expireDue();
		this.dispatcher.dispatchDue();

		assertThat(this.gateway.sentTo(this.momPhone)).extracting(PushMessage::title)
			.containsExactly("AI 정리가 안 됐어요");
	}

	@Test
	void 새_질문은_배정한_날_오전_8시에_가족_전체에게_간다() throws Exception {
		Instant nextQuestionAt = this.jdbc.queryForObject("SELECT next_question_at FROM families WHERE id = ?",
				Timestamp.class, this.familyId)
			.toInstant();
		this.clock.advanceTo(nextQuestionAt);

		this.assigner.assignDue();

		Instant eight = LocalDate.ofInstant(nextQuestionAt, SEOUL).atTime(LocalTime.of(8, 0)).atZone(SEOUL).toInstant();
		this.clock.advanceTo(eight.minusSeconds(1));
		this.dispatcher.dispatchDue();
		assertThat(this.gateway.sentTo(this.momPhone)).isEmpty();

		this.clock.advanceTo(eight);
		this.dispatcher.dispatchDue();
		for (String phone : List.of(this.momPhone, this.dadPhone, this.sonPhone)) {
			assertThat(this.gateway.sentTo(phone)).singleElement().satisfies(message -> {
				assertThat(message.title()).isEqualTo("이번 주 질문이 도착했어요");
				assertThat(message.data()).containsEntry("screen", "home")
					.containsEntry("familyId", String.valueOf(this.familyId));
			});
		}
		String secondQuestion = this.jdbc.queryForObject(
				"SELECT q.text FROM family_questions f JOIN questions q ON q.id = f.question_id "
						+ "WHERE f.family_id = ? AND f.week_number = 2",
				String.class, this.familyId);
		assertThat(this.gateway.sentTo(this.momPhone).get(0).body()).isEqualTo(secondQuestion);
	}

	@Test
	void 답변을_지우면_아직_보내지_않은_그_답변의_알림을_지운다() throws Exception {
		long answerId = this.uploads.answer(this.mom, this.familyId, 1);
		this.uploads.answer(this.mom, this.familyId, 1);

		this.api.delete(this.mom, "/families/" + this.familyId + "/answers/" + answerId)
			.andExpect(status().isNoContent());
		this.clock.advance(Duration.ofMinutes(10));
		this.dispatcher.dispatchDue();

		assertThat(this.gateway.sentTo(this.dadPhone)).isEmpty();
		assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM push_deliveries", Long.class)).isZero();
	}

	private String register(String accessToken) throws Exception {
		String token = "ExponentPushToken[" + UUID.randomUUID().toString().replace("-", "") + "]";
		this.api.post(accessToken, "/families/" + this.familyId + "/push-devices", "{\"token\":\"" + token + "\"}")
			.andExpect(status().isNoContent());
		return token;
	}

	private String claim() throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/claim").header("X-Dev-Worker", "true"))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private void uploadThumbnail(String job) throws Exception {
		HttpResponse<String> response = this.http.send(
				HttpRequest.newBuilder(URI.create(JsonPath.read(job, "$.thumbnailUploadUrl")))
					.header(HttpHeaders.CONTENT_TYPE, "image/jpeg")
					.PUT(HttpRequest.BodyPublishers.ofString("jpeg"))
					.build(),
				HttpResponse.BodyHandlers.ofString());
		assertThat(response.statusCode()).isEqualTo(200);
	}

	/** 워커처럼 결과를 보고한다. TRANSCODE와 THUMBNAIL만 바꾸고 나머지는 성공이다. */
	private void report(String job, String transcode, String thumbnail) throws Exception {
		String probe = thumbnail.contains("PERMANENT") ? thumbnail : "{\"status\":\"SUCCEEDED\"}";
		String rest = thumbnail.contains("PERMANENT") ? "{\"status\":\"SKIPPED\"}" : "{\"status\":\"SUCCEEDED\"}";
		String last = thumbnail.contains("PERMANENT") ? "{\"status\":\"SKIPPED\"}" : thumbnail;
		this.mvc
			.perform(MockMvcRequestBuilders.post("/internal/analysis-jobs/" + jobIdOf(job) + "/result")
				.header("X-Dev-Worker", "true")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"attempt\":" + JsonPath.read(job, "$.attempt") + ",\"stages\":{\"PROBE\":" + probe
						+ ",\"TRANSCODE\":" + transcode + ",\"TRANSCRIBE\":" + rest + ",\"SUMMARIZE\":" + rest
						+ ",\"THUMBNAIL\":" + last + "},\"transcript\":\"엄마는 고양이 같아요\",\"title\":\"우리집 동물원\","
						+ "\"summary\":\"엄마는 고양이\"}"))
			.andExpect(status().isNoContent());
	}

	private static long jobIdOf(String job) {
		return ((Number) JsonPath.read(job, "$.jobId")).longValue();
	}

}
