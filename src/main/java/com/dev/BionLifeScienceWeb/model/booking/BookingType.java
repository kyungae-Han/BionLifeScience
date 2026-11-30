package com.dev.BionLifeScienceWeb.model.booking;

/**
 * 신청 유형. 기획 보고서 §4 1단계.
 *
 * 금액 계산식이 유형마다 다르다 (보고서 §4 표).
 * VISIT_SELF 는 방문 측정비에 배율(기본 0.7 = 30% 할인)을 곱한다.
 */
public enum BookingType {

	SHIP("발송 측정", "Sample Shipping"),
	VISIT("방문 측정", "On-site Measurement"),
	VISIT_SELF("방문 직접 촬영", "On-site Self Imaging");

	private final String koLabel;
	private final String enLabel;

	BookingType(String koLabel, String enLabel) {
		this.koLabel = koLabel;
		this.enLabel = enLabel;
	}

	public String getKoLabel() {
		return koLabel;
	}

	public String getEnLabel() {
		return enLabel;
	}

	/** 방문해서 일정을 잡는 유형인지. 발송은 캘린더 칸을 점유하지 않는다 */
	public boolean isVisit() {
		return this == VISIT || this == VISIT_SELF;
	}

	/** 모르는 값이면 null. 화면에서 온 문자열을 그대로 믿지 않는다 */
	public static BookingType of(String value) {
		if (value == null) {
			return null;
		}
		for (BookingType type : values()) {
			if (type.name().equalsIgnoreCase(value.trim())) {
				return type;
			}
		}
		return null;
	}
}
