package com.woorizip.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * A-29: API 서버 코드에 서비스 주소(http(s)://, ws(s)://, IP, localhost)를 문자열로 쓰지 않는다. 주소는 설정(프로필과
 * 환경 변수)에서 읽는다(ADR 0006, ADR 0014). 앱과 공유 패키지 코드는 apps/mobile의 service-address-test가 본다.
 */
class ServiceAddressTest {

	/** Gradle은 테스트를 apps/api에서 실행한다. */
	static final Path SOURCES = Path.of("src/main/java");

	/**
	 * 우리 서비스 주소가 아닌 외부 서비스 주소만 허용한다.
	 * <ul>
	 * <li>Expo 푸시 서비스 주소의 기본값. {@code woorizip.push.expo-base-url}로 바꿀 수 있고, 테스트는 가짜 서버 주소를
	 * 넣는다.</li>
	 * <li>S3 업로드 주소. 설정의 버킷 이름과 리전으로 S3 주소를 만든다. 주소를 바꾸려면 버킷이나 리전 설정을 바꾼다.</li>
	 * </ul>
	 */
	static final Set<String> ALLOWED = Set.of("com/woorizip/infra/push/PushProperties.java",
			"com/woorizip/infra/storage/S3PostPolicySigner.java");

	static final Pattern ADDRESS = Pattern
		.compile("\"(?:(?:https?|wss?)://|[^\"]*(?<![\\d.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\d.])|[^\"]*\\blocalhost\\b)");

	@Test
	void 코드_안에_서비스_주소를_문자열로_쓰지_않는다() throws IOException {
		List<String> found;
		try (Stream<Path> files = Files.walk(SOURCES)) {
			found = files.filter(file -> file.toString().endsWith(".java"))
				.filter(file -> !ALLOWED.contains(SOURCES.relativize(file).toString().replace('\\', '/')))
				.flatMap(ServiceAddressTest::addressLines)
				.toList();
		}
		assertThat(found).isEmpty();
	}

	private static Stream<String> addressLines(Path file) {
		try {
			List<String> lines = Files.readAllLines(file);
			return lines.stream()
				.filter(line -> !line.strip().startsWith("*") && !line.strip().startsWith("//"))
				.filter(line -> ADDRESS.matcher(line).find())
				.map(line -> SOURCES.relativize(file) + ": " + line.strip());
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

}
