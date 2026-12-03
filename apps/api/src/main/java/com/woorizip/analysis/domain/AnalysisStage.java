package com.woorizip.analysis.domain;

/** 워커의 분석 단계 (03-architecture 6장). 0단계에는 EMBED가 없다. */
public enum AnalysisStage {

	/** 코덱, 해상도, 길이 확인. 파일을 읽을 수 없으면 영구 실패다. */
	PROBE,

	/** 재생용 영상(H.264 mp4, 720p). 원본 형식이 맞으면 실행하지 않는다. */
	TRANSCODE,

	/** 받아쓰기(transcript). 실패하면 요약도 할 수 없다. */
	TRANSCRIBE,

	/** 제목과 요약. 실패하면 기본값이다. */
	SUMMARIZE,

	/** 썸네일. 실패하면 기본 이미지다. */
	THUMBNAIL

}
