package com.woorizip.notification;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.woorizip.MutableClock;
import com.woorizip.TestClockConfiguration;
import com.woorizip.TestcontainersConfiguration;
import com.woorizip.family.api.FamilyTestSupport;
import com.woorizip.infra.push.FakePushGateway;
import com.woorizip.infra.push.PushMessage;
import com.woorizip.notification.application.PushDispatcher;
import com.woorizip.notification.application.PushOutbox;
import com.woorizip.notification.application.PushOutbox.PushNotice;
import com.woorizip.notification.application.PushReceiptChecker;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 알림을 받을 기기와 발송 장치 (docs/plans/push.md "PR 1"). 발송은 가짜 발송으로 확인한다(ADR 0016). 알림은 원인 대신
 * 테스트가 {@link PushOutbox}로 넣는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({ TestcontainersConfiguration.class, TestClockConfiguration.class, FamilyTestSupport.class })
class PushDeliveryTest {

	@Autowired
	FamilyTestSupport api;

	@Autowired
	PushOutbox outbox;

	@Autowired
	PushDispatcher dispatcher;

	@Autowired
	PushReceiptChecker receipts;

	@Autowired
	FakePushGateway gateway;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	TransactionTemplate tx;

	@Autowired
	MutableClock clock;

	private String mom;

	private long familyId;

	private long momMember;

	/** 다른 테스트가 남긴 알림이 섞이지 않게 비우고, 새 가족을 만든다. */
	@BeforeEach
	void newFamily() throws Exception {
		this.jdbc.update("DELETE FROM push_deliveries");
		this.gateway.reset();
		this.mom = this.api.newUser("엄마");
		this.familyId = this.api.createFamily(this.mom, "우리집", "엄마");
		this.momMember = memberIdOf(this.mom);
	}

	@Test
	void 기기를_등록하면_내_기기가_되고_다른_구성원이_같은_토큰을_등록하면_그쪽으로_옮겨진다() throws Exception {
		String token = newToken();

		register(this.mom, this.familyId, token).andExpect(status().isNoContent());
		register(this.mom, this.familyId, token).andExpect(status().isNoContent());
		assertThat(deviceOwners(token)).containsExactly(this.momMember);

		String neighbor = this.api.newUser("이웃");
		long neighborFamily = this.api.createFamily(neighbor, "옆집", "아빠");
		register(neighbor, neighborFamily, token).andExpect(status().isNoContent());

		assertThat(deviceOwners(token)).containsExactly(memberIdOf(neighbor));
	}

	@Test
	void 내_기기에서만_토큰을_해제하고_없는_토큰을_해제해도_성공이다() throws Exception {
		String token = newToken();
		register(this.mom, this.familyId, token);
		String dad = this.api.join(this.mom, this.familyId, "아빠");

		unregister(dad, this.familyId, token).andExpect(status().isNoContent());
		assertThat(deviceOwners(token)).hasSize(1);

		unregister(this.mom, this.familyId, token).andExpect(status().isNoContent());
		assertThat(deviceOwners(token)).isEmpty();
		unregister(this.mom, this.familyId, token).andExpect(status().isNoContent());
	}

	@Test
	void 빈_토큰이나_너무_긴_토큰은_거부한다() throws Exception {
		register(this.mom, this.familyId, " ").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		register(this.mom, this.familyId, "x".repeat(256)).andExpect(status().isBadRequest());
	}

	@Test
	void 알림은_구성원의_기기마다_한_번씩_가고_같은_원인으로_다시_넣어도_한_번이다() throws Exception {
		String momPhone = newToken();
		String momTablet = newToken();
		String dadPhone = newToken();
		register(this.mom, this.familyId, momPhone);
		register(this.mom, this.familyId, momTablet);
		String dad = this.api.join(this.mom, this.familyId, "아빠");
		register(dad, this.familyId, dadPhone);

		assertThat(enqueue("TEST:" + this.familyId, List.of(this.momMember, memberIdOf(dad)), now())).isEqualTo(3);
		assertThat(enqueue("TEST:" + this.familyId, List.of(this.momMember, memberIdOf(dad)), now())).isZero();

		assertThat(this.dispatcher.dispatchDue()).isEqualTo(3);

		for (String token : List.of(momPhone, momTablet, dadPhone)) {
			List<PushMessage> sent = this.gateway.sentTo(token);
			assertThat(sent).hasSize(1);
			assertThat(sent.get(0).title()).isEqualTo("제목");
			assertThat(sent.get(0).data()).containsEntry("screen", "home")
				.containsEntry("familyId", String.valueOf(this.familyId));
		}
		assertThat(deliveries()).extracting(row -> row.get("status")).containsOnly("SENT");
		assertThat(deliveries()).allSatisfy(row -> {
			assertThat(row.get("ticket_id")).isNotNull();
			assertThat(((Timestamp) row.get("receipt_check_after")).toInstant())
				.isEqualTo(now().plus(Duration.ofMinutes(15)));
		});
		assertThat(this.dispatcher.dispatchDue()).isZero();
	}

	@Test
	void 원인이_롤백되면_알림도_없다() throws Exception {
		register(this.mom, this.familyId, newToken());

		this.tx.executeWithoutResult(status -> {
			this.outbox.enqueue(notice("TEST:rollback"), List.of(this.momMember), now());
			status.setRollbackOnly();
		});

		assertThat(deliveries()).isEmpty();
	}

	@Test
	void 보낼_시각_전에는_보내지_않는다() throws Exception {
		String token = newToken();
		register(this.mom, this.familyId, token);
		enqueue("TEST:later", List.of(this.momMember), now().plus(Duration.ofHours(2)));

		this.dispatcher.dispatchDue();
		assertThat(this.gateway.sentTo(token)).isEmpty();

		this.clock.advance(Duration.ofHours(2));
		this.dispatcher.dispatchDue();
		assertThat(this.gateway.sentTo(token)).hasSize(1);
	}

	@Test
	void 요청이_일시적으로_실패하면_1분_5분_15분_뒤_다시_보내고_네_번째도_실패하면_끝낸다() throws Exception {
		String token = newToken();
		register(this.mom, this.familyId, token);
		enqueue("TEST:retry", List.of(this.momMember), now());
		this.gateway.failNext(4, true);

		this.dispatcher.dispatchDue();
		for (Duration wait : List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15))) {
			assertThat(deliveries().get(0)).containsEntry("status", "PENDING");
			this.clock.advance(wait.minusSeconds(1));
			this.dispatcher.dispatchDue();
			this.clock.advance(Duration.ofSeconds(1));
			this.dispatcher.dispatchDue();
		}

		assertThat(deliveries().get(0)).containsEntry("status", "FAILED").containsEntry("attempts", 4);
		assertThat(this.gateway.sentTo(token)).isEmpty();
	}

	@Test
	void 요청이_일시적으로_실패한_뒤_다시_보내면_간다() throws Exception {
		String token = newToken();
		register(this.mom, this.familyId, token);
		enqueue("TEST:retry-once", List.of(this.momMember), now());
		this.gateway.failNext(1, true);

		this.dispatcher.dispatchDue();
		this.clock.advance(Duration.ofMinutes(1));
		this.dispatcher.dispatchDue();

		assertThat(deliveries().get(0)).containsEntry("status", "SENT").containsEntry("attempts", 1);
		assertThat(this.gateway.sentTo(token)).hasSize(1);
	}

	@Test
	void 다시_보내도_같은_실패는_바로_끝낸다() throws Exception {
		register(this.mom, this.familyId, newToken());
		enqueue("TEST:bad-request", List.of(this.momMember), now());
		this.gateway.failNext(1, false);

		this.dispatcher.dispatchDue();

		assertThat(deliveries().get(0)).containsEntry("status", "FAILED").containsEntry("attempts", 1);
	}

	@Test
	void 티켓이_무효_토큰이면_그_기기를_지우고_다른_기기는_보낸다() throws Exception {
		String stale = newToken();
		String fresh = newToken();
		register(this.mom, this.familyId, stale);
		register(this.mom, this.familyId, fresh);
		this.gateway.unregister(stale);
		enqueue("TEST:stale", List.of(this.momMember), now());

		this.dispatcher.dispatchDue();

		assertThat(deviceOwners(stale)).isEmpty();
		assertThat(deviceOwners(fresh)).hasSize(1);
		assertThat(deliveries()).hasSize(1).first().satisfies(row -> assertThat(row).containsEntry("status", "SENT"));
	}

	@Test
	void 보낸_지_15분이_지나면_영수증을_확인하고_무효_토큰이면_기기를_지운다() throws Exception {
		String ok = newToken();
		String stale = newToken();
		register(this.mom, this.familyId, ok);
		register(this.mom, this.familyId, stale);
		enqueue("TEST:receipts", List.of(this.momMember), now());
		this.dispatcher.dispatchDue();
		this.gateway.receiptSaysUnregistered(ticketOf(stale));

		this.clock.advance(Duration.ofMinutes(15).minusSeconds(1));
		assertThat(this.receipts.checkDue()).isZero();
		this.clock.advance(Duration.ofSeconds(1));
		assertThat(this.receipts.checkDue()).isEqualTo(2);

		assertThat(deviceOwners(stale)).isEmpty();
		assertThat(deviceOwners(ok)).hasSize(1);
		assertThat(deliveries()).hasSize(1).first().satisfies(row -> assertThat(row.get("receipt_checked_at")).isNotNull());
		assertThat(this.receipts.checkDue()).isZero();
	}

	@Test
	void 영수증이_없으면_다음에_다시_보고_24시간이_지나면_확인을_끝낸다() throws Exception {
		String token = newToken();
		register(this.mom, this.familyId, token);
		enqueue("TEST:missing-receipt", List.of(this.momMember), now());
		this.dispatcher.dispatchDue();
		this.gateway.receiptMissing(ticketOf(token));

		this.clock.advance(Duration.ofMinutes(15));
		assertThat(this.receipts.checkDue()).isZero();
		this.clock.advance(Duration.ofHours(24));
		assertThat(this.receipts.checkDue()).isEqualTo(1);

		assertThat(deliveries().get(0).get("receipt_checked_at")).isNotNull();
		assertThat(deviceOwners(token)).hasSize(1);
	}

	@Test
	void 끝난_지_7일이_지난_알림은_지운다() throws Exception {
		register(this.mom, this.familyId, newToken());
		enqueue("TEST:old", List.of(this.momMember), now());
		this.dispatcher.dispatchDue();

		this.clock.advance(Duration.ofDays(7).minusSeconds(1));
		this.receipts.deleteOldFinished();
		assertThat(deliveries()).hasSize(1);
		this.clock.advance(Duration.ofSeconds(1));
		this.receipts.deleteOldFinished();
		assertThat(deliveries()).isEmpty();
	}

	@Test
	void 발송_스케줄러가_여럿이_동시에_돌아도_알림은_한_번씩만_간다() throws Exception {
		List<String> tokens = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			String token = newToken();
			tokens.add(token);
			register(this.mom, this.familyId, token);
		}
		enqueue("TEST:concurrent", List.of(this.momMember), now());

		List<Callable<Integer>> dispatchers = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			dispatchers.add(this.dispatcher::dispatchDue);
		}
		concurrently(dispatchers);

		assertThat(tokens).allSatisfy(token -> assertThat(this.gateway.sentTo(token)).hasSize(1));
	}

	private int enqueue(String causeKey, List<Long> memberIds, Instant sendAfter) {
		return this.tx.execute(status -> this.outbox.enqueue(notice(causeKey), memberIds, sendAfter));
	}

	private PushNotice notice(String causeKey) {
		return new PushNotice(causeKey, "제목", "본문",
				Map.of("screen", "home", "familyId", String.valueOf(this.familyId)));
	}

	private ResultActions register(String token, long familyId, String pushToken) throws Exception {
		return this.api.post(token, "/families/" + familyId + "/push-devices", "{\"token\":\"" + pushToken + "\"}");
	}

	private ResultActions unregister(String token, long familyId, String pushToken) throws Exception {
		return this.api.delete(token, "/families/" + familyId + "/push-devices?token=" + pushToken);
	}

	private Instant now() {
		return this.clock.instant();
	}

	private static String newToken() {
		return "ExponentPushToken[" + UUID.randomUUID().toString().replace("-", "") + "]";
	}

	private long memberIdOf(String accessToken) throws Exception {
		return this.jdbc.queryForObject("SELECT id FROM members WHERE user_id = ? AND status = 'ACTIVE'", Long.class,
				this.api.userIdOf(accessToken));
	}

	private List<Long> deviceOwners(String token) {
		return this.jdbc.queryForList("SELECT member_id FROM push_devices WHERE token = ?", Long.class, token);
	}

	private List<Map<String, Object>> deliveries() {
		return this.jdbc.queryForList("SELECT * FROM push_deliveries ORDER BY id");
	}

	private String ticketOf(String token) {
		return this.jdbc.queryForObject("SELECT p.ticket_id FROM push_deliveries p JOIN push_devices d "
				+ "ON d.id = p.device_id WHERE d.token = ?", String.class, token);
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
