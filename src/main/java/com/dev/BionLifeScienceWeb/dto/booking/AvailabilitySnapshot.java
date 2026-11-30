package com.dev.BionLifeScienceWeb.dto.booking;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.dev.BionLifeScienceWeb.model.booking.AnalysisBookingSlot;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;
import com.dev.BionLifeScienceWeb.model.booking.SlotState;

/**
 * 어떤 구간의 "지금 상태" 를 한 번에 떠 온 것.
 *
 * 왜 이렇게 두나: 예전에는 날짜 하나를 물을 때마다 휴무일·점유를 다시 읽었다.
 * 부르는 쪽이 반복문 안에서 물으니 예약 한 건에 쿼리가 스무 번 넘게 나갔다.
 * 이제 **쿼리 두 번으로 구간을 떠 오고, 판정은 전부 메모리에서** 한다.
 *
 * 들고 있는 동안 다른 사람이 승인할 수 있으므로 이것만으로 중복 확정을 막지는 못한다.
 * 마지막 판단은 analysis_booking_slot 의 유니크 제약이 한다.
 */
public final class AvailabilitySnapshot {

	private final AnalysisSetting setting;
	private final LocalDate today;
	private final LocalDate earliest;
	private final LocalDate latest;

	/** 날짜 → 그 날을 닫는 휴무 줄들 */
	private final Map<LocalDate, List<Holiday>> holidays;

	/** 날짜 → 반일 → 이미 차 있는 seq 들 */
	private final Map<LocalDate, Map<SlotKind, Set<Integer>>> taken;

	public AvailabilitySnapshot(AnalysisSetting setting, LocalDate today, LocalDate earliest, LocalDate latest,
			Map<LocalDate, List<Holiday>> holidays, List<AnalysisBookingSlot> slots) {
		this.setting = setting;
		this.today = today;
		this.earliest = earliest;
		this.latest = latest;
		this.holidays = holidays;

		Map<LocalDate, Map<SlotKind, Set<Integer>>> map = new HashMap<>();
		for (AnalysisBookingSlot slot : slots) {
			map.computeIfAbsent(slot.getSlotDate(), k -> new HashMap<>())
					.computeIfAbsent(slot.getSlotHalf(), k -> new java.util.HashSet<>())
					.add(slot.getSlotSeq());
		}
		this.taken = map;
	}

	public LocalDate today() {
		return today;
	}

	public LocalDate earliest() {
		return earliest;
	}

	public LocalDate latest() {
		return latest;
	}

	public AnalysisSetting setting() {
		return setting;
	}

	public int capacity() {
		return Math.max(1, setting.getSlotCapacity());
	}

	/**
	 * 한 칸의 상태.
	 *
	 * @param applyRange 고객 신청이면 true. 관리자 확정이면 false —
	 *                   고객이 가장 이른 날로 신청하고 담당자가 다음 날 승인하면
	 *                   그 날짜가 이미 기간 안쪽으로 들어와 승인이 막히기 때문이다.
	 */
	public SlotState state(LocalDate date, SlotKind half, boolean applyRange) {
		if (applyRange && (date.isBefore(earliest) || date.isAfter(latest))) {
			return SlotState.OUT_OF_RANGE;
		}
		if (!applyRange && date.isBefore(today)) {
			return SlotState.OUT_OF_RANGE;
		}
		if (isWeekend(date)) {
			return SlotState.HOLIDAY;
		}
		for (Holiday holiday : holidays.getOrDefault(date, List.of())) {
			if (holiday.closes(half)) {
				return SlotState.HOLIDAY;
			}
		}
		return usedCount(date, half) >= capacity() ? SlotState.FULL : SlotState.OPEN;
	}

	/** 그 칸에서 아직 비어 있는 가장 작은 순번. 없으면 -1 */
	public int freeSeq(LocalDate date, SlotKind half) {
		Set<Integer> used = taken.getOrDefault(date, Map.of()).getOrDefault(half, Set.of());
		for (int seq = 0; seq < capacity(); seq++) {
			if (!used.contains(seq)) {
				return seq;
			}
		}
		return -1;
	}

	private int usedCount(LocalDate date, SlotKind half) {
		return taken.getOrDefault(date, Map.of()).getOrDefault(half, Set.of()).size();
	}

	public static boolean isWeekend(LocalDate date) {
		return date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
	}
}
