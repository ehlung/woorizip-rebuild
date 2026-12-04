package com.woorizip.infra.push;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Expo 푸시 서비스로 보낸다 (ADR 0007, Expo 문서 "Send notifications with Expo push service").
 *
 * <p>보내기는 {@code POST /--/api/v2/push/send}에 알림 배열을, 영수증(push receipt)은 {@code POST /--/api/v2/push/getReceipts}에 티켓(push ticket)
 * ID를 보낸다. Expo는 기본으로 인증 없이 받는다. access token(enhanced push security)은 운영 배포 전에 다시
 * 본다(docs/plans/push.md 남은 일).
 */
@Component
@Conditional(PushGatewayConditions.UseExpo.class)
@EnableConfigurationProperties(PushProperties.class)
public class ExpoPushGateway implements PushGateway {

	private final RestClient client;

	ExpoPushGateway(PushProperties properties) {
		this(RestClient.builder()
			.requestFactory(requestFactory())
			.baseUrl(properties.expoBaseUrl().toString()));
	}

	/** 테스트가 흉내 낸 서버에 묶은 builder를 넘긴다. */
	ExpoPushGateway(RestClient.Builder builder) {
		this.client = builder.build();
	}

	private static JdkClientHttpRequestFactory requestFactory() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		factory.setReadTimeout(Duration.ofSeconds(15));
		return factory;
	}

	@Override
	public List<PushTicket> send(List<PushMessage> messages) {
		List<ExpoMessage> body = messages.stream().map(ExpoMessage::of).toList();
		SendResponse response = call(() -> this.client.post()
			.uri("/--/api/v2/push/send")
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON)
			.body(body)
			.retrieve()
			.body(SendResponse.class));
		if (response == null || response.data() == null || response.data().size() != messages.size()) {
			throw new PushRequestException("Expo가 보낸 알림 수만큼 티켓을 주지 않았다", true, null);
		}
		return response.data().stream().map(ExpoResult::toTicket).toList();
	}

	@Override
	public Map<String, PushReceipt> receipts(List<String> ticketIds) {
		ReceiptsResponse response = call(() -> this.client.post()
			.uri("/--/api/v2/push/getReceipts")
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON)
			.body(Map.of("ids", ticketIds))
			.retrieve()
			.body(ReceiptsResponse.class));
		if (response == null || response.data() == null) {
			return Map.of();
		}
		return response.data()
			.entrySet()
			.stream()
			.collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().toReceipt()));
	}

	/** 429와 5xx, 연결 실패는 다시 보낼 만하고, 다른 오류는 다시 보내도 같다(Expo 문서 "Retry on failure"). */
	private static <T> T call(java.util.function.Supplier<T> request) {
		try {
			return request.get();
		}
		catch (RestClientResponseException ex) {
			int status = ex.getStatusCode().value();
			boolean retryable = status == 429 || status >= 500;
			throw new PushRequestException("Expo 요청 실패 " + status + ": " + ex.getResponseBodyAsString(), retryable,
					ex);
		}
		catch (ResourceAccessException ex) {
			throw new PushRequestException("Expo에 연결하지 못했다: " + ex.getMessage(), true, ex);
		}
	}

	/** Expo 문서 "Message request format". 소리는 기기의 기본 알림음이다. */
	record ExpoMessage(String to, String title, String body, Map<String, String> data, String sound) {

		static ExpoMessage of(PushMessage message) {
			return new ExpoMessage(message.to(), message.title(), message.body(), message.data(), "default");
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record SendResponse(List<ExpoResult> data) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record ReceiptsResponse(Map<String, ExpoResult> data) {
	}

	/** 티켓과 영수증의 공통 모양(Expo 문서 "Push ticket format", "Push receipt response format"). */
	@JsonIgnoreProperties(ignoreUnknown = true)
	record ExpoResult(String status, String id, String message, Details details) {

		PushTicket toTicket() {
			return "ok".equals(this.status) ? PushTicket.accepted(this.id) : PushTicket.rejected(errorCode(), this.message);
		}

		PushReceipt toReceipt() {
			return "ok".equals(this.status) ? new PushReceipt(null, null) : new PushReceipt(errorCode(), this.message);
		}

		private String errorCode() {
			return (this.details != null && this.details.error() != null) ? this.details.error() : "Unknown";
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Details(String error) {
	}

}
