package com.dev.BionLifeScienceWeb.controller.booking;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.dev.BionLifeScienceWeb.service.booking.BookingIcalAccess;
import com.dev.BionLifeScienceWeb.service.booking.BookingIcalService;

import lombok.RequiredArgsConstructor;

/**
 * iCal 구독 피드. 기획 보고서 §6 "장비·일정 현황" 을 달력 쪽에서 받는다.
 *
 * 주소는 `/calendar/booking/{토큰}.ics` 다. 로그인 없이 열린다 —
 * 하이웍스의 외부 캘린더 구독은 주소만 가지고 가져가기 때문이다.
 * 그래서 토큰이 사실상 비밀번호다. 추측할 수 없게 길어야 한다.
 *
 * 주소에 점(.)이 들어 있어 DynamicPageController 의 `/{basePath:[^.]+}` 와 겹치지 않는다.
 * 그 정규식이 점을 받지 않기 때문이다 (CLAUDE.md §4).
 */
@RestController
@RequiredArgsConstructor
public class BookingIcalController {

	private final BookingIcalAccess icalAccess;
	private final BookingIcalService icalService;

	@GetMapping(value = "/calendar/booking/{token}.ics", produces = "text/calendar;charset=UTF-8")
	public ResponseEntity<String> feed(@PathVariable String token) {
		if (!icalAccess.matches(token)) {
			// 틀린 토큰과 설정되지 않은 서버를 같게 다룬다.
			// 응답이 다르면 토큰이 있는지 없는지를 알려 주게 된다
			return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
		}

		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType("text/calendar;charset=UTF-8"))
				// 검색엔진에 올라가면 안 된다. 명함의 거래 서류와 같은 처리다
				.header("X-Robots-Tag", "noindex, nofollow")
				.header("Cache-Control", "no-store")
				.body(icalService.render());
	}
}
