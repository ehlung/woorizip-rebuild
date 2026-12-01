package com.woorizip.question.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.woorizip.MutableClock;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.family.api.FamilyTestSupport;
import com.woorizip.family.domain.FamilyRepository;
import com.woorizip.question.application.QuestionAssigner;
import com.woorizip.question.domain.QuestionSchedule;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * 주차 질문 배정과 조회 (docs/plans/questions.md). 배정은 같은 DB의 다른 테스트 가족도 함께 처리하므로, 처리할 가족이
 * 없을 때까지 반복해서 돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class })
class WeeklyQuestionTest {

	private static final String FIRST_QUESTION = "우리 가족을 동물에 비유하면 각자 무엇일까요? 나는 무엇인가요?";

	private static final String SECOND_QUESTION = "요즘 빠지지 않고 챙겨 먹는 게 있나요? 가족에게 소개해 주세요.";

	@Autowired
	FamilyTestSupport api;

	@Autowired
	MutableClock clock;

	@Autowired
	QuestionAssigner assigner;

	@Autowired
	FamilyRepository families;

	@Test
	void 가족을_만들면_1주차_질문이_바로_배정된다() throws Exception {
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");

		this.api.get(mom, "/families/" + familyId + "/questions/current")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.weekNumber").value(1))
			.andExpect(jsonPath("$.text").value(FIRST_QUESTION))
			.andExpect(jsonPath("$.assignedAt").value(this.clock.instant().toString()));
	}

	@Test
	void 다음_월요일_오전_6시가_되어야_2주차가_배정되고_목록은_최근_주차부터다() throws Exception {
		moveTo(DayOfWeek.WEDNESDAY, LocalTime.of(10, 0));
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");

		moveTo(DayOfWeek.MONDAY, LocalTime.of(5, 59));
		assignAllDue();
		this.api.get(mom, "/families/" + familyId + "/questions/current").andExpect(jsonPath("$.weekNumber").value(1));

		this.clock.advance(Duration.ofMinutes(1));
		assignAllDue();
		this.api.get(mom, "/families/" + familyId + "/questions/current")
			.andExpect(jsonPath("$.weekNumber").value(2))
			.andExpect(jsonPath("$.text").value(SECOND_QUESTION));
		this.api.get(mom, "/families/" + familyId + "/questions")
			.andExpect(jsonPath("$.length()").value(2))
			.andExpect(jsonPath("$[0].weekNumber").value(2))
			.andExpect(jsonPath("$[1].weekNumber").value(1));
	}

	@Test
	void 일요일에_만들_때_방장이_그다음_월요일을_고르면_1주차를_한_주_더_둔다() throws Exception {
		moveTo(DayOfWeek.SUNDAY, LocalTime.of(10, 0));
		String mom = this.api.newUser("엄마");
		long longFirstWeek = this.api.createFamily(mom, "우리집", "엄마", "FOLLOWING_MONDAY");
		String dad = this.api.newUser("아빠");
		long nextMonday = this.api.createFamily(dad, "옆집", "아빠");

		moveTo(DayOfWeek.MONDAY, LocalTime.of(6, 0));
		assignAllDue();
		this.api.get(mom, "/families/" + longFirstWeek + "/questions/current")
			.andExpect(jsonPath("$.weekNumber").value(1));
		this.api.get(dad, "/families/" + nextMonday + "/questions/current").andExpect(jsonPath("$.weekNumber").value(2));

		this.clock.advance(Duration.ofDays(7));
		assignAllDue();
		this.api.get(mom, "/families/" + longFirstWeek + "/questions/current")
			.andExpect(jsonPath("$.weekNumber").value(2));
	}

	@Test
	void 배정을_여러_서버가_동시에_돌려도_한_주에_질문은_하나다() throws Exception {
		moveTo(DayOfWeek.WEDNESDAY, LocalTime.of(10, 0));
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		moveTo(DayOfWeek.MONDAY, LocalTime.of(6, 0));

		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(5);
		try {
			List<Future<Integer>> runs = new ArrayList<>();
			for (int i = 0; i < 5; i++) {
				runs.add(pool.submit(() -> {
					start.await();
					return this.assigner.assignDue();
				}));
			}
			start.countDown();
			for (Future<Integer> run : runs) {
				run.get();
			}
		}
		finally {
			pool.shutdownNow();
		}
		assignAllDue();

		this.api.get(mom, "/families/" + familyId + "/questions").andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void 질문_52개를_다_쓰면_더_배정하지_않는다() throws Exception {
		moveTo(DayOfWeek.WEDNESDAY, LocalTime.of(10, 0));
		String mom = this.api.newUser("엄마");
		long familyId = this.api.createFamily(mom, "우리집", "엄마");
		moveTo(DayOfWeek.MONDAY, LocalTime.of(6, 0));
		for (int week = 2; week <= 52; week++) {
			assignAllDue();
			this.clock.advance(Duration.ofDays(7));
		}
		this.api.get(mom, "/families/" + familyId + "/questions/current").andExpect(jsonPath("$.weekNumber").value(52));

		assignAllDue();

		this.api.get(mom, "/families/" + familyId + "/questions/current").andExpect(jsonPath("$.weekNumber").value(52));
		assertThat(this.families.findById(familyId).orElseThrow().getNextQuestionAt()).isNull();
	}

	private void assignAllDue() {
		while (this.assigner.assignDue() > 0) {
			// 배정한 가족은 다음 시각이 미래로 바뀌므로 반복은 끝난다.
		}
	}

	/** 한국 시간으로 다음에 오는 그 요일 그 시각으로 시계를 옮긴다. */
	private void moveTo(DayOfWeek day, LocalTime time) {
		ZonedDateTime now = this.clock.instant().atZone(QuestionSchedule.ZONE);
		ZonedDateTime target = now.toLocalDate().with(TemporalAdjusters.nextOrSame(day)).atTime(time)
			.atZone(QuestionSchedule.ZONE);
		if (!target.isAfter(now)) {
			target = target.plusWeeks(1);
		}
		this.clock.advanceTo(target.toInstant());
	}

}
