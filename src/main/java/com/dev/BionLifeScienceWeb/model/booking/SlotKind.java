package com.dev.BionLifeScienceWeb.model.booking;

import java.util.Collections;
import java.util.List;

/**
 * 하루 안에서 고르는 칸. 기획 보고서 §5.
 *
 * 고객이 희망 일정으로 고르는 것도, 관리자가 확정하는 것도, 휴무로 닫는 것도 이 세 가지다.
 * 낱말을 한 벌로 쓰려고 세 자리에서 같은 enum 을 쓴다.
 *
 * 저장은 반일(오전/오후) 단위다. 종일은 두 행이 된다 —
 * 8시간 측정이 오전과 오후를 함께 점유한다는 보고서 §5 규칙이 그 모양이다.
 */
public enum SlotKind {

	MORNING("오전", "Morning"),
	AFTERNOON("오후", "Afternoon"),
	FULL_DAY("종일", "Full day");

	private final String koLabel;
	private final String enLabel;

	SlotKind(String koLabel, String enLabel) {
		this.koLabel = koLabel;
		this.enLabel = enLabel;
	}

	public String getKoLabel() {
		return koLabel;
	}

	public String getEnLabel() {
		return enLabel;
	}

	/**
	 * 이 칸이 실제로 점유하는 반일 목록.
	 * 점유 행을 넣고 빼는 쪽은 늘 이 메서드를 거친다. 종일을 한 행으로 세는 실수를 막는다.
	 */
	public List<SlotKind> halves() {
		if (this == FULL_DAY) {
			return List.of(MORNING, AFTERNOON);
		}
		return Collections.singletonList(this);
	}

	/** 저장할 수 있는 반일인지. FULL_DAY 는 점유 행의 값이 될 수 없다 */
	public boolean isHalf() {
		return this != FULL_DAY;
	}

	/** 모르는 값이면 null */
	public static SlotKind of(String value) {
		if (value == null) {
			return null;
		}
		for (SlotKind kind : values()) {
			if (kind.name().equalsIgnoreCase(value.trim())) {
				return kind;
			}
		}
		return null;
	}
}
