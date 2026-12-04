package com.woorizip.infra.push;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withRawStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Expo 푸시 서비스와 주고받는 모양 (Expo 문서 "Send notifications with Expo push service", 2026-12-03 확인). 응답은
 * 문서의 예시 모양으로 흉내 낸다. 실제 Expo로는 실기기를 확인할 때 보낸다(ADR 0016).
 */
class ExpoPushGatewayTest {

	private MockRestServiceServer expo;

	private ExpoPushGateway gateway;

	@BeforeEach
	void bind() {
		RestClient.Builder builder = RestClient.builder().baseUrl("https://exp.host");
		this.expo = MockRestServiceServer.bindTo(builder).build();
		this.gateway = new ExpoPushGateway(builder);
	}

	@Test
	void 알림_배열을_보내고_보낸_순서대로_티켓을_받는다() {
		this.expo.expect(requestTo("https://exp.host/--/api/v2/push/send"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().json("""
					[{"to":"ExponentPushToken[a]","title":"새 질문","body":"질문 문구","data":{"screen":"home"},"sound":"default"},
					 {"to":"ExponentPushToken[b]","title":"새 질문","body":"질문 문구","data":{"screen":"home"},"sound":"default"}]
					"""))
			.andRespond(withSuccess("""
					{"data":[
					  {"status":"ok","id":"XXXXXXXX-XXXX-XXXX-XXXX-XXXXXXXXXXXX"},
					  {"status":"error","message":"\\"ExponentPushToken[b]\\" is not a registered push notification recipient",
					   "details":{"error":"DeviceNotRegistered"}}
					]}
					""", MediaType.APPLICATION_JSON));

		List<PushTicket> tickets = this.gateway.send(List.of(message("ExponentPushToken[a]"),
				message("ExponentPushToken[b]")));

		assertThat(tickets.get(0).ok()).isTrue();
		assertThat(tickets.get(0).id()).isEqualTo("XXXXXXXX-XXXX-XXXX-XXXX-XXXXXXXXXXXX");
		assertThat(tickets.get(1).ok()).isFalse();
		assertThat(tickets.get(1).deviceNotRegistered()).isTrue();
		this.expo.verify();
	}

	@Test
	void 요청이_429나_5xx면_다시_보낼_만하고_400이면_아니다() {
		this.expo.expect(requestTo("https://exp.host/--/api/v2/push/send"))
			.andRespond(withRawStatus(429).body("{\"errors\":[{\"code\":\"TOO_MANY_REQUESTS\"}]}"));
		assertThatThrownBy(() -> this.gateway.send(List.of(message("ExponentPushToken[a]"))))
			.isInstanceOfSatisfying(PushRequestException.class, ex -> assertThat(ex.isRetryable()).isTrue());

		bind();
		this.expo.expect(requestTo("https://exp.host/--/api/v2/push/send"))
			.andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		assertThatThrownBy(() -> this.gateway.send(List.of(message("ExponentPushToken[a]"))))
			.isInstanceOfSatisfying(PushRequestException.class, ex -> assertThat(ex.isRetryable()).isTrue());

		bind();
		this.expo.expect(requestTo("https://exp.host/--/api/v2/push/send"))
			.andRespond(withStatus(HttpStatus.BAD_REQUEST)
				.body("{\"errors\":[{\"code\":\"PUSH_TOO_MANY_NOTIFICATIONS\"}]}")
				.contentType(MediaType.APPLICATION_JSON));
		assertThatThrownBy(() -> this.gateway.send(List.of(message("ExponentPushToken[a]"))))
			.isInstanceOfSatisfying(PushRequestException.class, ex -> assertThat(ex.isRetryable()).isFalse());
	}

	@Test
	void 티켓_수가_보낸_수와_다르면_다시_보낼_만한_실패로_본다() {
		this.expo.expect(requestTo("https://exp.host/--/api/v2/push/send"))
			.andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> this.gateway.send(List.of(message("ExponentPushToken[a]"))))
			.isInstanceOfSatisfying(PushRequestException.class, ex -> assertThat(ex.isRetryable()).isTrue());
	}

	@Test
	void 티켓_ID로_영수증을_받고_모르는_ID는_빠진다() {
		this.expo.expect(requestTo("https://exp.host/--/api/v2/push/getReceipts"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().json("{\"ids\":[\"ok-id\",\"stale-id\",\"unknown-id\"]}"))
			.andRespond(withSuccess("""
					{"data":{
					  "ok-id":{"status":"ok"},
					  "stale-id":{"status":"error","message":"The device cannot receive push notifications anymore",
					              "details":{"error":"DeviceNotRegistered"}}
					}}
					""", MediaType.APPLICATION_JSON));

		Map<String, PushReceipt> receipts = this.gateway.receipts(List.of("ok-id", "stale-id", "unknown-id"));

		assertThat(receipts).containsOnlyKeys("ok-id", "stale-id");
		assertThat(receipts.get("ok-id").error()).isNull();
		assertThat(receipts.get("stale-id").deviceNotRegistered()).isTrue();
	}

	private static PushMessage message(String to) {
		return new PushMessage(to, "새 질문", "질문 문구", Map.of("screen", "home"));
	}

}
