package com.dev.BionLifeScienceWeb.dto.booking;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Getter;
import lombok.Setter;

/**
 * 고객 신청서에서 올라오는 값. 기획 보고서 §4 의 5단계를 한 번에 받는다.
 *
 * 화면은 한 장이고 JS 가 단계를 오가므로 제출은 한 번뿐이다.
 * **여기 담긴 값은 하나도 믿지 않는다.** 서비스에서 유형·일정·인증·동의·금액을 모두 다시 본다.
 *
 * 금액 칸이 없는 것은 일부러다. 화면이 보낸 금액을 저장하면 조작할 수 있다.
 */
@Getter
@Setter
public class BookingForm {

	/** SHIP / VISIT / VISIT_SELF */
	private String bookingType;

	private int sampleCount;
	private int extraPointSets;
	private int visit4hCount;
	private int visit8hCount;
	private int reportCount;

	/** 긴급 대응 희망. 금액에는 들어가지 않는다 */
	private boolean urgent;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate shipDate;

	private String sampleNote;

	/**
	 * 희망 날짜. 방문은 최대 3개 (보고서 §4·§5).
	 *
	 * LocalDate 목록이 아니라 문자열로 받는다. 목록 원소에 날짜 형식을 입히는 변환은
	 * 설정에 따라 달라질 수 있어, 서비스에서 한 개씩 직접 해석하고 잘못된 값은 거절한다.
	 */
	private List<String> wishDates = new ArrayList<>();

	/** 희망 날짜와 같은 순서의 칸 목록. MORNING / AFTERNOON / FULL_DAY */
	private List<String> wishSlots = new ArrayList<>();

	private String companyName;
	private String applicantName;
	private String phone;
	private String email;

	/** 개인정보 수집·이용 동의 (보고서 §3 필수 보조) */
	private boolean privacyAgree;

	/** 이메일 인증을 끝내면 받은 1회용 토큰 */
	private String verifyToken;

	/** 같은 요청이 두 번 와도 한 건만 들어가게 하는 키. 화면이 만들어 보낸다 */
	private String idempotencyKey;
}
