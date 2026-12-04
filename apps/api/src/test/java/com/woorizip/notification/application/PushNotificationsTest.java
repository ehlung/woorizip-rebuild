package com.woorizip.notification.application;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** 알림 문구에서 호칭 뒤에 붙는 조사 (docs/plans/push.md "PR 2"). */
class PushNotificationsTest {

	@Test
	void 끝_글자에_받침이_있으면_이_없으면_가를_붙인다() {
		assertThat(PushNotifications.subjectParticle("엄마")).isEqualTo("가");
		assertThat(PushNotifications.subjectParticle("할머니")).isEqualTo("가");
		assertThat(PushNotifications.subjectParticle("아들")).isEqualTo("이");
		assertThat(PushNotifications.subjectParticle("딸")).isEqualTo("이");
		assertThat(PushNotifications.subjectParticle("큰삼촌")).isEqualTo("이");
	}

	@Test
	void 한글이_아니면_둘_다_적는다() {
		assertThat(PushNotifications.subjectParticle("Mom")).isEqualTo("이(가)");
		assertThat(PushNotifications.subjectParticle("아빠2")).isEqualTo("이(가)");
	}

}
