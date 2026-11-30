package com.dev.BionLifeScienceWeb.dto.booking;

import java.time.LocalDate;

import com.dev.BionLifeScienceWeb.model.booking.SlotKind;

/**
 * 휴무·예약 불가일 한 줄. 기획 보고서 §5·§8.
 *
 * 테이블이 아니라 설정 한 칸(analysis_setting.holidays)에 글로 들어 있다.
 * 한 해에 수십 줄뿐이고, 설정 캐시에 같이 올라타 달력을 그릴 때 조회가 0이 된다.
 *
 * 저장 모양:  2026-12-25|FULL_DAY|성탄절
 */
public record Holiday(LocalDate date, SlotKind half, String reason) {

	/** 이 줄이 주어진 반일을 닫는지. FULL_DAY 는 그 날 전체를 닫는다 */
	public boolean closes(SlotKind slot) {
		return half == SlotKind.FULL_DAY || half == slot;
	}

	/** 그 날 전체가 닫히는지. 영업일 계산에서 빼는 기준이다 */
	public boolean closesWholeDay() {
		return half == SlotKind.FULL_DAY;
	}

	/** 설정 칸에 적는 한 줄 */
	public String toLine() {
		return date + "|" + half.name() + "|" + (reason == null ? "" : reason);
	}

	/** 한 줄을 읽는다. 꼴이 틀리면 null — 잘못 적힌 줄 하나가 달력 전체를 깨뜨리지 않게 */
	public static Holiday parse(String line) {
		if (line == null || line.isBlank()) {
			return null;
		}
		String[] parts = line.trim().split("\\|", 3);
		try {
			LocalDate date = LocalDate.parse(parts[0].trim());
			SlotKind half = parts.length > 1 ? SlotKind.of(parts[1]) : null;
			String reason = parts.length > 2 ? parts[2].trim() : null;
			return new Holiday(date, half == null ? SlotKind.FULL_DAY : half,
					reason == null || reason.isEmpty() ? null : reason);
		} catch (RuntimeException e) {
			return null;
		}
	}
}
