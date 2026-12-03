package com.woorizip.analysis.application;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 분석 작업 설정 (docs/plans/answers.md "PR 4-1").
 *
 * @param claimWait 가져갈 작업이 없을 때 워커의 요청을 붙잡고 기다리는 최대 시간(long polling, 03-architecture 5장)
 * @param claimPollInterval 기다리는 동안 작업이 생겼는지 다시 보는 간격
 */
@ConfigurationProperties("woorizip.analysis")
public record AnalysisProperties(@DefaultValue("20s") Duration claimWait,
		@DefaultValue("1s") Duration claimPollInterval) {
}
