package com.woorizip.analysis.domain;

/** 분석 실패의 종류 (ADR 0004의 1번). 종류를 알 수 없는 오류는 일시적 실패로 본다. */
public enum AnalysisErrorKind {

	/** 외부 AI의 과부하나 일시 오류, 네트워크 끊김, 워커가 멈춰 lease 만료. 간격을 늘려 다시 시도한다. */
	TRANSIENT,

	/** 영상 파일 손상, 지원하지 않는 형식. 다시 시도하지 않는다. */
	PERMANENT

}
