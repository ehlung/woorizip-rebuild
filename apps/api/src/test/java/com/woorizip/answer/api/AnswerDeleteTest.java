package com.woorizip.answer.api;

import java.time.Duration;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.MutableClock;
import com.woorizip.S3MockConfiguration;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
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

/**
 * 답변 삭제와 저장소 정리 (docs/plans/answers.md "PR 2-2"). 답변 행은 요청에서 바로 지우고, S3 영상 폴더는 삭제 작업이
 * 지운다. 테스트는 스케줄을 끄고 삭제 작업을 직접 돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class,
		AnswerTestSupport.class, S3MockConfiguration.class })
class AnswerDeleteTest {

	@Autowired
	FamilyTestSupport api;

	@Autowired
	AnswerTestSupport uploads;

	@Autowired
	MutableClock clock;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void A69_내_답변을_지우면_바로_보이지_않고_영상_폴더는_삭제_작업이_지운다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		AnswerTestSupport.Session session = this.uploads.issue(mom, familyId, 1);
		this.uploads.upload(session, "video/mp4");
		long answerId = answerIdOf(this.uploads.complete(mom, familyId, session.id()));
		String folder = AnswerTestSupport.folderOf(familyId, session.id());
		String video = AnswerTestSupport.videoKey(familyId, session.id());
		String thumbnail = folder + "thumbnail.jpg";
		this.uploads.put(thumbnail, "image/jpeg");

		delete(mom, familyId, answerId).andExpect(status().isNoContent());

		this.api.get(mom, "/families/" + familyId + "/answers/" + answerId).andExpect(status().isNotFound());
		this.api.get(mom, "/families/" + familyId + "/questions/1/answers")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(0));
		this.api.get(mom, "/families/" + familyId + "/questions")
			.andExpect(jsonPath("$[0].answerCount").value(0))
			.andExpect(jsonPath("$[0].answeredByMe").value(false));
		assertThat(count("SELECT COUNT(*) FROM answers WHERE id = ?", answerId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM analysis_jobs WHERE answer_id = ?", answerId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM upload_sessions WHERE id = ?", session.id())).isZero();

		// 파일은 응답 뒤 삭제 작업이 지운다. 바로 한 번, lease(15분)가 끝난 1분 뒤 한 번 더 지운다.
		assertThat(this.uploads.contentTypeOf(video)).isEqualTo("video/mp4");
		assertThat(this.uploads.deletionsOf(folder)).containsExactly(this.clock.instant(),
				this.clock.instant().plus(Duration.ofMinutes(16)));
		this.uploads.runDeletions();
		assertThat(this.uploads.contentTypeOf(video)).isNull();
		assertThat(this.uploads.contentTypeOf(thumbnail)).isNull();
		assertThat(this.uploads.deletionsOf(folder)).hasSize(1);

		// 취소된 워커가 lease 안에 늦게 올린 썸네일도 두 번째 삭제가 지운다.
		this.uploads.put(thumbnail, "image/jpeg");
		this.clock.advance(Duration.ofMinutes(15));
		this.uploads.runDeletions();
		assertThat(this.uploads.contentTypeOf(thumbnail)).isEqualTo("image/jpeg");
		this.clock.advance(Duration.ofMinutes(1));
		this.uploads.runDeletions();
		assertThat(this.uploads.contentTypeOf(thumbnail)).isNull();
		assertThat(this.uploads.deletionsOf(folder)).isEmpty();
	}

	@Test
	void 지운_뒤에는_같은_질문에_처음처럼_다시_답한다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);

		delete(mom, familyId, answerId).andExpect(status().isNoContent());

		AnswerTestSupport.Session session = this.uploads.issue(mom, familyId, 1);
		assertThat(session.retake()).isFalse();
		this.uploads.upload(session, "video/mp4");
		long newAnswerId = answerIdOf(this.uploads.complete(mom, familyId, session.id()));
		assertThat(newAnswerId).isNotEqualTo(answerId);
		this.api.get(mom, "/families/" + familyId + "/questions/1/answers")
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].answerId").value(newAnswerId));
	}

	@Test
	void 지우기_전에_받은_다시_찍기_세션을_지운_뒤에_완료하면_새_답변이_된다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);
		AnswerTestSupport.Session retake = this.uploads.issue(mom, familyId, 1);
		assertThat(retake.retake()).isTrue();
		this.uploads.upload(retake, "video/mp4");

		delete(mom, familyId, answerId).andExpect(status().isNoContent());

		long newAnswerId = answerIdOf(this.uploads.complete(mom, familyId, retake.id()));
		assertThat(newAnswerId).isNotEqualTo(answerId);
		this.api.get(mom, "/families/" + familyId + "/answers/" + newAnswerId)
			.andExpect(jsonPath("$.analysisStatus").value("ANALYZING"));
		assertThat(this.uploads.contentTypeOf(AnswerTestSupport.videoKey(familyId, retake.id())))
			.isEqualTo("video/mp4");
	}

	@Test
	void 다시_찍은_답변을_지우면_모든_작업과_세션이_지워지고_두_영상_폴더가_모두_지워진다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		AnswerTestSupport.Session first = this.uploads.issue(mom, familyId, 1);
		this.uploads.upload(first, "video/mp4");
		long answerId = answerIdOf(this.uploads.complete(mom, familyId, first.id()));
		AnswerTestSupport.Session retake = this.uploads.issue(mom, familyId, 1);
		this.uploads.upload(retake, "video/mp4");
		this.uploads.complete(mom, familyId, retake.id()).andExpect(status().isOk());
		assertThat(count("SELECT COUNT(*) FROM analysis_jobs WHERE answer_id = ?", answerId)).isEqualTo(2);

		delete(mom, familyId, answerId).andExpect(status().isNoContent());

		assertThat(count("SELECT COUNT(*) FROM analysis_jobs WHERE answer_id = ?", answerId)).isZero();
		assertThat(count("SELECT COUNT(*) FROM upload_sessions WHERE id IN (?, ?)", first.id(), retake.id())).isZero();
		this.uploads.runDeletions();
		assertThat(this.uploads.contentTypeOf(AnswerTestSupport.videoKey(familyId, first.id()))).isNull();
		assertThat(this.uploads.contentTypeOf(AnswerTestSupport.videoKey(familyId, retake.id()))).isNull();
	}

	@Test
	void A36_작성자가_아닌_구성원은_다른_사람의_답변을_지울_수_없다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String dad = this.api.join(mom, familyId, "아빠");
		AnswerTestSupport.Session session = this.uploads.issue(mom, familyId, 1);
		this.uploads.upload(session, "video/mp4");
		long answerId = answerIdOf(this.uploads.complete(mom, familyId, session.id()));

		delete(dad, familyId, answerId).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		this.api.get(dad, "/families/" + familyId + "/answers/" + answerId).andExpect(status().isOk());
		assertThat(this.uploads.deletionsOf(AnswerTestSupport.folderOf(familyId, session.id()))).isEmpty();
	}

	@Test
	void A34_다른_가족의_답변이나_없는_답변을_지우려_하면_404다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		String neighbor = this.api.newUser("이웃");
		long neighborFamily = this.api.createFamily(neighbor, "옆집", "아빠");
		long neighborAnswer = this.uploads.answer(neighbor, neighborFamily, 1);

		for (long answerId : new long[] { neighborAnswer, Long.MAX_VALUE }) {
			delete(mom, familyId, answerId).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		}
		this.api.get(neighbor, "/families/" + neighborFamily + "/answers/" + neighborAnswer)
			.andExpect(status().isOk());
	}

	@Test
	void 이미_지운_답변을_다시_지우면_404다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		long answerId = this.uploads.answer(mom, familyId, 1);

		delete(mom, familyId, answerId).andExpect(status().isNoContent());
		delete(mom, familyId, answerId).andExpect(status().isNotFound());
	}

	private ResultActions delete(String token, long familyId, long answerId) throws Exception {
		return this.api.delete(token, "/families/" + familyId + "/answers/" + answerId);
	}

	private long count(String sql, Object... args) {
		return this.jdbc.queryForObject(sql, Long.class, args);
	}

	private static long answerIdOf(ResultActions completed) throws Exception {
		String body = completed.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(body, "$.answerId")).longValue();
	}

}
