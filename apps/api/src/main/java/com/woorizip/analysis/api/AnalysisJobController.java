package com.woorizip.analysis.api;

import com.woorizip.analysis.application.AnalysisJobClaimer;
import com.woorizip.analysis.application.AnalysisJobClaimer.ClaimedJob;
import com.woorizip.analysis.application.AnalysisResultReceiver;
import com.woorizip.analysis.application.AnalysisResultReceiver.AnalysisReport;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 워커만 부르는 내부 API (03-architecture 5장 "내부 API", docs/plans/answers.md "PR 4-1"). 앱용 명세에는 넣지 않는다.
 * 보호는 {@code InternalApiSecurityConfig}가 맡는다.
 */
@Hidden
@RestController
class AnalysisJobController {

	private final AnalysisJobClaimer claimer;

	private final AnalysisResultReceiver results;

	AnalysisJobController(AnalysisJobClaimer claimer, AnalysisResultReceiver results) {
		this.claimer = claimer;
		this.results = results;
	}

	/** 다음 작업을 가져간다. 없으면 최대 20초 기다리고, 끝내 없으면 204다. */
	@PostMapping("/internal/analysis-jobs/claim")
	ResponseEntity<ClaimedJob> claim() {
		return this.claimer.claim().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}

	/**
	 * 한 시도의 결과를 보고한다. 지난 시도이거나 끝난 작업이면 409이고, 워커는 그 결과를 버린다(ADR 0004의 3번).
	 */
	@PostMapping("/internal/analysis-jobs/{jobId}/result")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void report(@PathVariable long jobId, @RequestBody AnalysisReport report) {
		this.results.receive(jobId, report);
	}

}
