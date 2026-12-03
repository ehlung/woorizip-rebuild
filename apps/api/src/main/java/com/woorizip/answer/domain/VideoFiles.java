package com.woorizip.answer.domain;

import java.time.Duration;
import java.util.UUID;

import com.woorizip.analysis.domain.AnalysisJob;

/**
 * 답변 영상의 S3 경로 (docs/plans/answers.md 2026-12-03). 업로드 한 건마다 {@code families/{familyId}/videos/{sessionId}/}
 * 아래에 원본, 재생용 영상, 썸네일을 둔다. 영상을 지울 때는 이 경로를 통째로 지운다.
 */
public final class VideoFiles {

	static final String ORIGINAL = "original.mp4";

	/** 워커가 올리는 썸네일(03-architecture 6장의 THUMBNAIL). */
	public static final String THUMBNAIL = "thumbnail.jpg";

	/** 워커가 형식을 바꿔 올리는 재생용 영상(03-architecture 6장의 TRANSCODE). */
	public static final String PLAYBACK = "playback.mp4";

	/**
	 * 영상을 지운 뒤 한 번 더 지우기까지의 시간. 취소된 워커가 lease 안에 늦게 올린 파일까지 지운다(03-architecture 9장).
	 * 워커에 준 쓰기 주소는 lease와 함께 만료된다.
	 */
	public static final Duration DELETE_AGAIN_AFTER = AnalysisJob.LEASE.plusMinutes(1);

	private VideoFiles() {
	}

	static String original(long familyId, UUID sessionId) {
		return "families/" + familyId + "/videos/" + sessionId + "/" + ORIGINAL;
	}

	/**
	 * 원본과 같은 폴더에 둘 파일의 키. V9 전에 만든 로컬 답변의 키는 폴더가 없어 null이다.
	 */
	public static String nextTo(String videoKey, String fileName) {
		return videoKey.endsWith("/" + ORIGINAL) ? prefixOf(videoKey) + fileName : null;
	}

	/**
	 * 영상 키가 속한 경로. V9 전에 만든 로컬 답변의 키({@code videos/{familyId}/{sessionId}.mp4})는 폴더가 없으므로 그 키
	 * 하나만 지운다. 가족의 다른 영상까지 지우지 않게 한다.
	 */
	public static String prefixOf(String videoKey) {
		return videoKey.endsWith("/" + ORIGINAL) ? videoKey.substring(0, videoKey.length() - ORIGINAL.length())
				: videoKey;
	}

}
