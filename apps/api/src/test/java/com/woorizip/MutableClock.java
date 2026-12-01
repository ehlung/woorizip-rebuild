package com.woorizip;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/**
 * 테스트에서 앞으로 돌릴 수 있는 시계. 시작은 실제 현재 시각이고, 서버 시계(ClockConfig)처럼 마이크로초 단위로 끊는다.
 */
public class MutableClock extends Clock {

	private volatile Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

	public void advance(Duration duration) {
		this.now = this.now.plus(duration);
	}

	/** 앞으로만 옮긴다. 다른 테스트와 시계를 나눠 쓰므로 뒤로 돌리지 않는다. */
	public void advanceTo(Instant target) {
		if (target.isBefore(this.now)) {
			throw new IllegalArgumentException("시계는 앞으로만 옮긴다: " + target + " < " + this.now);
		}
		this.now = target.truncatedTo(ChronoUnit.MICROS);
	}

	@Override
	public Instant instant() {
		return this.now;
	}

	@Override
	public ZoneId getZone() {
		return ZoneOffset.UTC;
	}

	@Override
	public Clock withZone(ZoneId zone) {
		return this;
	}

}
