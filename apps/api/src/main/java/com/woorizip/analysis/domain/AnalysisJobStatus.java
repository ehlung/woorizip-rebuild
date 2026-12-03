package com.woorizip.analysis.domain;

/** 분석 작업의 상태 (03-architecture 5장 "작업 상태"). */
public enum AnalysisJobStatus {

	/** 워커가 가져가기를 기다린다. run_after가 지나야 넘긴다. */
	PENDING,

	/** 워커가 가져갔다. lease_until까지 결과가 와야 한다. */
	RUNNING,

	SUCCEEDED,

	/** 영구 실패이거나 재시도를 모두 썼다. */
	FAILED,

	/** 다시 찍어 영상이 바뀌었다. 이 작업의 결과는 반영하지 않는다. */
	CANCELLED;

	/** 기다리거나 처리 중이라 아직 끝나지 않았다. 다시 찍으면 취소한다. */
	public boolean isActive() {
		return this == PENDING || this == RUNNING;
	}

}
