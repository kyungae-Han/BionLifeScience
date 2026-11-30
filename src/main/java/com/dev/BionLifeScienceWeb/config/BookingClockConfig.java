package com.dev.BionLifeScienceWeb.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 날짜·시각의 기준 시계.
 *
 * 기획 보고서 §5·§8 이 모든 날짜·시간을 Asia/Seoul 로 못박았다.
 * 시스템 기본 시간대를 쓰면 서버 설정에 따라 "오늘" 이 달라져,
 * 신청 가능 기간 계산이 하루 밀릴 수 있다.
 *
 * 빈으로 둔 이유는 또 있다. 확인용 테스트에서 고정 시계로 갈아끼워
 * "5분이 지나면", "영업일 3일 뒤부터" 같은 규칙을 기다리지 않고 확인할 수 있다.
 */
@Configuration
public class BookingClockConfig {

	public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	@Bean
	Clock clock() {
		return Clock.system(SEOUL);
	}
}
