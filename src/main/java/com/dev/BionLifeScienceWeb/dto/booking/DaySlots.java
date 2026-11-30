package com.dev.BionLifeScienceWeb.dto.booking;

import java.time.LocalDate;

import com.dev.BionLifeScienceWeb.model.booking.SlotState;

/**
 * 캘린더의 하루. 오전·오후 두 칸의 상태만 담는다.
 *
 * **예약자 정보는 담지 않는다.** 이 값은 로그인 없이 열리는 주소로 그대로 나간다.
 */
public record DaySlots(LocalDate date, SlotState morning, SlotState afternoon) {

	/** 종일로 잡을 수 있는지. 오전·오후가 모두 비어 있어야 한다 */
	public boolean fullDayOpen() {
		return morning.isBookable() && afternoon.isBookable();
	}
}
