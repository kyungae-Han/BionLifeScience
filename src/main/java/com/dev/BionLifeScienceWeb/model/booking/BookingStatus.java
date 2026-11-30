package com.dev.BionLifeScienceWeb.model.booking;

import java.util.Set;

/**
 * 예약 상태. 기획 보고서 §6 "상태 전이".
 *
 * 접수 → 검토 중 → 견적·일정 안내 → 확정 순으로 간다.
 * 발송 측정은 확정 뒤에 시료 수령 → 측정 완료 → 결과 회신이 이어진다.
 * 어느 단계에서든 취소로 갈 수 있고, 반려는 확정 전에만 한다.
 *
 * 캘린더 칸은 **신청이 들어온 순간** 잡는다 (2026-11-30 변경).
 * 접수·검토·견적 단계도 칸을 들고 있고, 반려·취소하면 풀린다.
 * holdsSlot() 은 '확정 이후인지' 를 묻는 것이지 '칸을 들고 있는지' 가 아니다.
 */
public enum BookingStatus {

	RECEIVED("접수", "Received"),
	REVIEWING("검토 중", "Reviewing"),
	QUOTED("견적·일정 안내", "Quote sent"),
	CONFIRMED("확정", "Confirmed"),
	SAMPLE_RECEIVED("시료 수령", "Sample received"),
	MEASURED("측정 완료", "Measured"),
	REPORTED("결과 회신", "Reported"),
	REJECTED("반려", "Rejected"),
	CANCELLED("취소", "Cancelled");

	private final String koLabel;
	private final String enLabel;

	BookingStatus(String koLabel, String enLabel) {
		this.koLabel = koLabel;
		this.enLabel = enLabel;
	}

	public String getKoLabel() {
		return koLabel;
	}

	public String getEnLabel() {
		return enLabel;
	}

	/** 더 이상 바뀌지 않는 상태. 여기서는 승인도 일정 변경도 안 된다 */
	private static final Set<BookingStatus> CLOSED = Set.of(REJECTED, CANCELLED, REPORTED);

	public boolean isClosed() {
		return CLOSED.contains(this);
	}

	/**
	 * 확정 이후인지.
	 *
	 * 칸을 들고 있는지와는 다르다. 칸은 접수 때 이미 잡는다.
	 * 이 메서드는 '승인이 끝났는가' 를 묻는 곳에서만 쓴다.
	 */
	public boolean holdsSlot() {
		return this == CONFIRMED || this == SAMPLE_RECEIVED || this == MEASURED;
	}

	/** 아직 담당자가 보지 않았거나 검토 중인지. 관리자 목록에서 맨 위로 올린다 */
	public boolean isOpen() {
		return this == RECEIVED || this == REVIEWING || this == QUOTED;
	}

	public static BookingStatus of(String value) {
		if (value == null) {
			return null;
		}
		for (BookingStatus status : values()) {
			if (status.name().equalsIgnoreCase(value.trim())) {
				return status;
			}
		}
		return null;
	}
}
