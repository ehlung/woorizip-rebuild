package com.woorizip.analysis.api;

import com.woorizip.analysis.application.AnalysisJobClaimer;
import com.woorizip.analysis.application.AnalysisJobClaimer.ClaimedJob;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 워커만 부르는 내부 API (03-architecture 5장 "내부 API", docs/plans/answers.md "PR 4-1"). 앱용 명세에는 넣지 않는다.
 * 보호는 {@code InternalApiSecurityConfig}가 맡는다.
 */
@Hidden
@RestController
class AnalysisJobController {

	private final AnalysisJobClaimer claimer;

	AnalysisJobController(AnalysisJobClaimer claimer) {
		this.claimer = claimer;
	}

	/** 다음 작업을 가져간다. 없으면 최대 20초 기다리고, 끝내 없으면 204다. */
	@PostMapping("/internal/analysis-jobs/claim")
	ResponseEntity<ClaimedJob> claim() {
		return this.claimer.claim().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
	}

}
