package com.woorizip.answer.api;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.family.api.FamilyTestSupport;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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

/** 답변 보기와 고치기 (docs/plans/answers.md "PR 2: 답변 보기와 고치기"). 답변은 앱처럼 업로드해서 만든다. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		AnswerTestSupport.class, S3MockConfiguration.class })
class AnswerViewTest {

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
	EntityManagerFactory entityManagerFactory;

	private final HttpClient http = HttpClient.newHttpClient();

	@Test
	void 주차_답변_목록은_올린_순서이고_제목이_없으면_질문_문구다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		long momAnswer = this.uploads.answer(mom, familyId, 1);
		long dadAnswer = this.uploads.answer(dad, familyId, 1);
		this.jdbc.update("UPDATE answers SET title = ? WHERE id = ?", "AI가 만든 제목", dadAnswer);

		this.api.get(dad, "/families/" + familyId + "/questions/1/answers")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].answerId").value(momAnswer))
			.andExpect(jsonPath("$[0].author.name").value("엄마"))
			.andExpect(jsonPath("$[0].author.relation").value("엄마"))
			.andExpect(jsonPath("$[0].title").value(FIRST_QUESTION))
			.andExpect(jsonPath("$[0].summary").doesNotExist())
			.andExpect(jsonPath("$[0].thumbnailUrl").doesNotExist())
			.andExpect(jsonPath("$[0].analysisStatus").value("ANALYZING"))
			.andExpect(jsonPath("$[0].mine").value(false))
			.andExpect(jsonPath("$[1].answerId").value(dadAnswer))
			.andExpect(jsonPath("$[1].title").value("AI가 만든 제목"))
			.andExpect(jsonPath("$[1].mine").value(true));
		this.api.get(dad, "/families/" + familyId + "/questions/5/answers").andExpect(status().isNotFound());
	}

	@Test
	void 상세의_재생_주소로_올린_영상을_받는다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);
		this.jdbc.update("UPDATE answers SET thumbnail_key = ? WHERE id = ?", "families/test/thumbnail.jpg", answerId);

		String body = detail(mom, familyId, answerId).andExpect(status().isOk())
			.andExpect(jsonPath("$.weekNumber").value(1))
			.andExpect(jsonPath("$.questionText").value(FIRST_QUESTION))
			.andExpect(jsonPath("$.title").value(FIRST_QUESTION))
			.andExpect(jsonPath("$.titleEdited").value(false))
			.andExpect(jsonPath("$.mine").value(true))
			.andReturn()
			.getResponse()
			.getContentAsString();

		String videoUrl = JsonPath.read(body, "$.videoUrl");
		HttpResponse<byte[]> video = this.http.send(HttpRequest.newBuilder(URI.create(videoUrl)).GET().build(),
				HttpResponse.BodyHandlers.ofByteArray());
		assertThat(video.statusCode()).isEqualTo(200);
		assertThat(video.body()).isEqualTo(AnswerTestSupport.VIDEO);
		assertThat((String) JsonPath.read(body, "$.thumbnailUrl")).contains("families/test/thumbnail.jpg");
	}

	@Test
	void 작성자는_제목과_요약을_고치고_다시_찍으면_고친_것도_비워진다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);

		edit(mom, familyId, answerId, "{\"title\":\"  우리집 동물원  \",\"summary\":\"엄마는 고양이\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("우리집 동물원"))
			.andExpect(jsonPath("$.titleEdited").value(true))
			.andExpect(jsonPath("$.summary").value("엄마는 고양이"))
			.andExpect(jsonPath("$.summaryEdited").value(true));
		edit(mom, familyId, answerId, "{\"summary\":\"\"}").andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("우리집 동물원"))
			.andExpect(jsonPath("$.summary").doesNotExist())
			.andExpect(jsonPath("$.summaryEdited").value(true));

		this.uploads.answer(mom, familyId, 1);
		detail(mom, familyId, answerId).andExpect(jsonPath("$.title").value(FIRST_QUESTION))
			.andExpect(jsonPath("$.titleEdited").value(false))
			.andExpect(jsonPath("$.summaryEdited").value(false));
	}

	@Test
	void 고칠_내용이_없거나_제목이_비었거나_길면_거부한다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);

		edit(mom, familyId, answerId, "{}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		edit(mom, familyId, answerId, "{\"title\":\"   \"}").andExpect(status().isBadRequest());
		edit(mom, familyId, answerId, "{\"title\":\"" + "가".repeat(101) + "\"}").andExpect(status().isBadRequest());
		detail(mom, familyId, answerId).andExpect(jsonPath("$.titleEdited").value(false));
	}

	@Test
	void A36_작성자가_아닌_구성원은_다른_사람의_답변을_고칠_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		long answerId = this.uploads.answer(mom, familyId, 1);

		edit(dad, familyId, answerId, "{\"title\":\"아빠가 바꾼 제목\"}").andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		detail(dad, familyId, answerId).andExpect(jsonPath("$.title").value(FIRST_QUESTION))
			.andExpect(jsonPath("$.mine").value(false));
	}

	@Test
	void A34_우리_가족_경로에_다른_가족의_답변_ID를_넣으면_없는_답변과_같이_404다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String neighbor = this.api.newUser("이웃");
		long neighborFamily = this.api.createFamily(neighbor, "옆집", "아빠");
		long neighborAnswer = this.uploads.answer(neighbor, neighborFamily, 1);

		for (long answerId : new long[] { neighborAnswer, Long.MAX_VALUE }) {
			detail(mom, familyId, answerId).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
			edit(mom, familyId, answerId, "{\"title\":\"바꾼 제목\"}").andExpect(status().isNotFound());
		}
		detail(neighbor, neighborFamily, neighborAnswer).andExpect(jsonPath("$.title").value(FIRST_QUESTION));
	}

	@Test
	void A53_답변_목록의_쿼리_수는_답변_수와_관계없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long small = this.api.createFamily(mom, "작은집", "엄마");
		this.uploads.answer(mom, small, 1);

		String grandma = this.api.newUser("할머니");
		long large = this.api.createFamily(grandma, "큰집", "할머니");
		long grandmaAnswer = this.uploads.answer(grandma, large, 1);
		String dad = this.api.join(grandma, large, "아빠");
		long dadAnswer = this.uploads.answer(dad, large, 1);
		String daughter = this.api.join(grandma, large, "딸");
		this.uploads.answer(daughter, large, 1);
		// 반응이 달린 답변이 있어도 답변마다 쿼리가 늘지 않는다.
		this.api.put(dad, "/families/" + large + "/answers/" + grandmaAnswer + "/reactions/LOVE");
		this.api.put(daughter, "/families/" + large + "/answers/" + grandmaAnswer + "/reactions/LAUGH");
		this.api.put(grandma, "/families/" + large + "/answers/" + dadAnswer + "/reactions/CLAP");

		long oneAnswer = countStatements(() -> this.api.get(mom, "/families/" + small + "/questions/1/answers")
			.andExpect(jsonPath("$.length()").value(1)));
		long threeAnswers = countStatements(() -> this.api.get(grandma, "/families/" + large + "/questions/1/answers")
			.andExpect(jsonPath("$.length()").value(3))
			.andExpect(jsonPath("$[0].reactionCount").value(2))
			.andExpect(jsonPath("$[1].reactionCount").value(1))
			.andExpect(jsonPath("$[2].reactionCount").value(0)));

		assertThat(threeAnswers).isEqualTo(oneAnswer);
	}

	@Test
	void 보관함_질문_목록에_답변_수와_내_답변_여부가_있다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		this.api.get(dad, "/families/" + familyId + "/questions")
			.andExpect(jsonPath("$[0].answerCount").value(0))
			.andExpect(jsonPath("$[0].answeredByMe").value(false));

		this.uploads.answer(mom, familyId, 1);

		this.api.get(dad, "/families/" + familyId + "/questions")
			.andExpect(jsonPath("$[0].weekNumber").value(1))
			.andExpect(jsonPath("$[0].answerCount").value(1))
			.andExpect(jsonPath("$[0].answeredByMe").value(false));
		this.api.get(mom, "/families/" + familyId + "/questions")
			.andExpect(jsonPath("$[0].answerCount").value(1))
			.andExpect(jsonPath("$[0].answeredByMe").value(true));
	}

	private ResultActions detail(String token, long familyId, long answerId) throws Exception {
		return this.api.get(token, "/families/" + familyId + "/answers/" + answerId);
	}

	private ResultActions edit(String token, long familyId, long answerId, String json) throws Exception {
		return this.mvc.perform(MockMvcRequestBuilders.patch("/families/" + familyId + "/answers/" + answerId)
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	/** 요청 하나가 DB에 보낸 SQL 문 수. Hibernate 통계를 잠깐 켜서 센다. */
	private long countStatements(ThrowingRunnable request) throws Exception {
		Statistics statistics = this.entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
		statistics.clear();
		statistics.setStatisticsEnabled(true);
		try {
			request.run();
			return statistics.getPrepareStatementCount();
		}
		finally {
			statistics.setStatisticsEnabled(false);
		}
	}

	@FunctionalInterface
	interface ThrowingRunnable {

		void run() throws Exception;

	}

}
