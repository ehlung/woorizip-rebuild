package com.woorizip.infra.storage;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S3 삭제 작업의 재시도 간격과 경로 모양 (docs/plans/answers.md "PR 2-2", docs/plans/account-deletion.md). */
class StorageDeletionTest {

	private static final Instant NOW = Instant.parse("2026-12-03T00:00:00Z");

	@Test
	void 실패하면_1분_5분_15분_뒤에_그_뒤로는_1시간마다_다시_한다() {
		StorageDeletion deletion = new StorageDeletion("families/1/videos/" + uuid() + "/", NOW, NOW);

		deletion.failed(NOW, "1");
		assertThat(deletion.getRunAfter()).isEqualTo(NOW.plus(Duration.ofMinutes(1)));
		deletion.failed(NOW, "2");
		assertThat(deletion.getRunAfter()).isEqualTo(NOW.plus(Duration.ofMinutes(5)));
		deletion.failed(NOW, "3");
		assertThat(deletion.getRunAfter()).isEqualTo(NOW.plus(Duration.ofMinutes(15)));
		for (int i = 0; i < 10; i++) {
			deletion.failed(NOW, "계속 실패");
			assertThat(deletion.getRunAfter()).isEqualTo(NOW.plus(Duration.ofHours(1)));
		}
		assertThat(deletion.getAttempts()).isEqualTo(13);
	}

	@Test
	void 영상_하나의_폴더와_이전_형식의_영상_키와_업로드_파일_키는_받는다() {
		new StorageDeletion("families/12/videos/" + uuid() + "/", NOW, NOW);
		new StorageDeletion("videos/12/" + uuid() + ".mp4", NOW, NOW);
		// 회원 탈퇴 때 업로드 파일도 지운다(docs/plans/account-deletion.md).
		new StorageDeletion("uploads/12/" + uuid() + ".mp4", NOW, NOW);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "/", "families/", "families/12/", "families/12/videos/", "families/12/videos",
			"families/12/videos/not-a-uuid/", "families/x/videos/0b6f0a8e-3c8e-4f0e-9a51-2a3c8b1d7e10/",
			"families/12/videos/0b6f0a8e-3c8e-4f0e-9a51-2a3c8b1d7e10", "videos/", "videos/12/", "uploads/", "uploads/12/",
			"uploads/12/0b6f0a8e-3c8e-4f0e-9a51-2a3c8b1d7e10", "uploads/x/0b6f0a8e-3c8e-4f0e-9a51-2a3c8b1d7e10.mp4" })
	void 버킷의_다른_곳을_가리키는_경로는_받지_않는다(String prefix) {
		assertThatThrownBy(() -> new StorageDeletion(prefix, NOW, NOW)).isInstanceOf(IllegalArgumentException.class);
	}

	private static String uuid() {
		return java.util.UUID.randomUUID().toString();
	}

}
