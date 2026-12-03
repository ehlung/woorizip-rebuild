package com.woorizip.answer.api;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import com.woorizip.family.api.FamilyTestSupport;
import com.woorizip.infra.storage.StorageDeleter;
import com.woorizip.infra.storage.StorageProperties;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 답변 테스트에서 앱처럼 업로드 세션을 받고, S3Mock에 폼으로 올리고, 완료를 알리는 도구. 테스트 클래스가
 * {@code @Import}로 등록하고 {@link FamilyTestSupport}와 S3MockConfiguration도 함께 등록한다.
 */
public class AnswerTestSupport {

	static final byte[] VIDEO = "fake mp4 bytes".getBytes(StandardCharsets.UTF_8);

	private final FamilyTestSupport api;

	private final S3Client s3;

	private final StorageProperties storage;

	private final StorageDeleter deleter;

	private final JdbcTemplate jdbc;

	private final HttpClient http = HttpClient.newHttpClient();

	AnswerTestSupport(FamilyTestSupport api, S3Client s3, StorageProperties storage, StorageDeleter deleter,
			JdbcTemplate jdbc) {
		this.api = api;
		this.s3 = s3;
		this.storage = storage;
		this.deleter = deleter;
		this.jdbc = jdbc;
	}

	/** 업로드 한 건의 영상 폴더(docs/plans/answers.md "PR 2-2"). */
	static String folderOf(long familyId, UUID sessionId) {
		return "families/" + familyId + "/videos/" + sessionId + "/";
	}

	/** 업로드 한 건의 원본 영상 키. */
	static String videoKey(long familyId, UUID sessionId) {
		return folderOf(familyId, sessionId) + "original.mp4";
	}

	/** 업로드부터 완료까지 마치고 답변 ID를 돌려준다. */
	public long answer(String token, long familyId, int weekNumber) throws Exception {
		Session session = issue(token, familyId, weekNumber);
		upload(session, "video/mp4");
		String body = complete(token, familyId, session.id()).andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return ((Number) JsonPath.read(body, "$.answerId")).longValue();
	}

	public Session issue(String token, long familyId, int weekNumber) throws Exception {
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

	public ResultActions complete(String token, long familyId, UUID sessionId) throws Exception {
		return this.api.post(token, "/families/" + familyId + "/upload-sessions/" + sessionId + "/complete", "");
	}

	/** 앱처럼 받은 필드를 순서대로 넣고 파일을 마지막에 넣어 보낸다. 형식만 바꿔 보낼 수 있다. */
	public void upload(Session session, String contentType) throws Exception {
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

	/** 버킷에 있는 파일의 형식. 없으면 null이다. */
	public String contentTypeOf(String key) {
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

	/**
	 * 스케줄러처럼 시각이 된 S3 삭제 작업을 처리한다. 테스트는 스케줄을 끄고 직접 부른다. 다른 테스트가 남긴 작업도 함께
	 * 처리하므로, 한 번에 처리하는 수를 넘어도 남지 않게 더 없을 때까지 부른다.
	 */
	public void runDeletions() {
		int done;
		do {
			done = this.deleter.runDue();
		}
		while (done > 0);
	}

	/** 경로의 남은 삭제 작업의 실행 시각, 이른 순서대로. */
	public List<Instant> deletionsOf(String prefix) {
		return this.jdbc
			.queryForList("SELECT run_after FROM storage_deletions WHERE prefix = ? ORDER BY run_after", Timestamp.class,
					prefix)
			.stream()
			.map(Timestamp::toInstant)
			.toList();
	}

	/** 워커가 썸네일 같은 파일을 올린 것처럼 버킷에 바로 넣는다. */
	public void put(String key, String contentType) {
		this.s3.putObject(request -> request.bucket(this.storage.bucket()).key(key).contentType(contentType),
				RequestBody.fromBytes(VIDEO));
	}

	private static void write(ByteArrayOutputStream out, String text) {
		out.writeBytes(text.getBytes(StandardCharsets.UTF_8));
	}

	public record Session(UUID id, boolean retake, String url, List<Map<String, String>> fields) {

		public String field(String name) {
			return this.fields.stream()
				.filter(field -> field.get("name").equals(name))
				.map(field -> field.get("value"))
				.findFirst()
				.orElseThrow();
		}

		public List<String> fieldNames() {
			return this.fields.stream().map(field -> field.get("name")).toList();
		}

	}

}
