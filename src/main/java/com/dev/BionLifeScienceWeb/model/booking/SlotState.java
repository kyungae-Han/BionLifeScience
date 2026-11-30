package com.dev.BionLifeScienceWeb.model.booking;

/**
 * 캘린더 한 칸의 상태. 기획 보고서 §5 "표시" 를 따른다.
 *
 * 색만으로 가르지 않고 문구를 함께 보여 준다 (보고서 §5).
 */
public enum SlotState {

	/** 가능 — 빈 칸 */
	OPEN("가능", "Available"),

	/** 예약 완료 — 확정 예약이 들어 있다 */
	FULL("예약 완료", "Reserved"),

	/** 휴무·불가 — 주말이거나 관리자가 닫았다 */
	HOLIDAY("휴무", "Closed"),

	/** 신청 가능 기간 밖 — 너무 이르거나 너무 멀다 */
	OUT_OF_RANGE("신청 불가", "Out of range");

	private final String koLabel;
	private final String enLabel;

	SlotState(String koLabel, String enLabel) {
		this.koLabel = koLabel;
		this.enLabel = enLabel;
	}

	public String getKoLabel() {
		return koLabel;
	}

	public String getEnLabel() {
		return enLabel;
	}

	public boolean isBookable() {
		return this == OPEN;
	}
}
