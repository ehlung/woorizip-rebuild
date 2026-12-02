package com.woorizip.answer.domain;

/**
 * 답변의 분석 상태 (03-architecture 5장 "답변의 분석 상태"). 세 상태 모두 가족에게 보이고 영상은 재생된다.
 */
public enum AnalysisStatus {

	/** 업로드가 끝났고 AI가 정리하는 중이다. 다시 찍으면 이 상태로 돌아간다. */
	ANALYZING,

	/** 모든 단계가 성공했다. */
	READY,

	/** 일부 또는 전체가 끝내 실패했다. 실패한 항목은 기본값으로 보인다. */
	ANALYSIS_FAILED

}
