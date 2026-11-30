package com.dev.BionLifeScienceWeb.service.booking;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.dev.BionLifeScienceWeb.dto.booking.AvailabilitySnapshot;
import com.dev.BionLifeScienceWeb.dto.booking.DaySlots;
import com.dev.BionLifeScienceWeb.dto.booking.Holiday;
import com.dev.BionLifeScienceWeb.exception.BookingNotAvailableException;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;
import com.dev.BionLifeScienceWeb.model.booking.SlotState;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingSlotRepository;

import lombok.RequiredArgsConstructor;

/**
 * 예약 가능 여부를 판정하는 **유일한 자리**.
 *
 * 캘린더 화면, 고객 제출 검사, 관리자 승인·일정 변경이 모두 이 클래스를 거친다.
 * 판정을 여러 곳에 두면 화면은 막는데 POST 는 통과하는 구멍이 생긴다 (기획 보고서 §5).
 *
 * ===== 구간을 한 번 떠 와서 메모리에서 판정한다 =====
 *
 * 예전에는 날짜 하나를 물을 때마다 휴무일·점유를 다시 읽었고, 부르는 쪽이 반복문 안에서
 * 물어서 예약 한 건에 쿼리가 스무 번 넘게 나갔다. 지금은 이렇다.
 *
 *   휴무일 → 설정 캐시에서 읽는다 (쿼리 0)
 *   점유   → 구간을 한 번 읽는다 (쿼리 1)
 *   판정   → 전부 메모리
 *
 * 규칙 (보고서 §5):
 * - 칸을 막는 것은 **확정 뒤 단계뿐이다.** 접수·검토 중·견적 안내는 막지 않는다
 * - 신청 가능 기간은 영업일 lead 일 뒤부터 maxAhead 일 이내
 * - 주말과 휴무일은 닫힌다. 반일만 닫을 수도 있다
 * - 기준 날짜는 Asia/Seoul 의 오늘이다 (주입된 Clock)
 */
@Service
@RequiredArgsConstructor
public class BookingAvailabilityService {

	private final BookingSettingService settingService;
	private final AnalysisBookingSlotRepository slotRepository;
	private final Clock clock;

	/** 기준이 되는 오늘. Asia/Seoul */
	public LocalDate today() {
		return LocalDate.now(clock);
	}

	/**
	 * 그 구간의 지금 상태를 한 번에 떠 온다. **쿼리 한 번**이다.
	 *
	 * 판정이 필요한 쪽은 이것을 받아 메모리에서 묻는다.
	 */
	public AvailabilitySnapshot snapshot(LocalDate from, LocalDate to) {
		AnalysisSetting setting = settingService.get();
		List<Holiday> holidays = settingService.holidays();
		LocalDate today = today();

		LocalDate earliest = earliestBookableDate(setting, today, holidays);
		LocalDate latest = today.plusDays(setting.getMaxAheadDays());

		return new AvailabilitySnapshot(setting, today, earliest, latest,
				groupHolidays(holidays), slotRepository.findBySlotDateBetween(from, to));
	}

	/** 날짜 하나만 볼 때 */
	public AvailabilitySnapshot snapshotOf(LocalDate date) {
		return snapshot(date, date);
	}

	/**
	 * 한 달치 칸 상태. 캘린더가 이것만 보고 그린다.
	 *
	 * 돌려주는 값에 **예약자 정보는 없다.** 이 결과는 로그인 없이 열리는 주소로 나간다.
	 */
	public List<DaySlots> monthView(YearMonth month) {
		LocalDate from = month.atDay(1);
		LocalDate to = month.atEndOfMonth();
		AvailabilitySnapshot snap = snapshot(from, to);

		List<DaySlots> days = new ArrayList<>();
		for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
			days.add(new DaySlots(date,
					snap.state(date, SlotKind.MORNING, true),
					snap.state(date, SlotKind.AFTERNOON, true)));
		}
		return days;
	}

	/* ── 고객 신청 ─────────────────────────────────────────────── */

	/**
	 * 그 날짜·칸으로 신청할 수 있는지. 불가면 예외를 던진다.
	 * 종일이면 오전·오후를 모두 본다. 한쪽만 막혀도 종일은 안 된다.
	 */
	public void assertBookable(LocalDate date, SlotKind kind) {
		assertBookable(snapshotOf(date), date, kind);
	}

	/** 이미 떠 온 상태로 본다. 같은 요청에서 여러 번 물을 때 쿼리를 더 치지 않는다 */
	public void assertBookable(AvailabilitySnapshot snap, LocalDate date, SlotKind kind) {
		check(snap, date, kind, true, "날짜와 시간대를 골라 주세요.");
	}

	/* ── 관리자 확정 ───────────────────────────────────────────── */

	/**
	 * 관리자가 확정·일정 변경을 할 수 있는지.
	 *
	 * 고객 신청과 달리 **신청 가능 기간을 보지 않는다.**
	 * 고객이 가장 이른 날짜로 신청하고 담당자가 다음 날 승인하면 그 날짜가
	 * 이미 기간 안쪽으로 들어와 있어, 같은 규칙을 쓰면 승인 자체가 막힌다.
	 * 담당자는 고객과 통화해 내일로도 잡을 수 있어야 한다.
	 *
	 * 대신 지난 날짜·휴무·이미 찬 칸은 그대로 막는다.
	 */
	public void assertManageable(LocalDate date, SlotKind kind) {
		assertManageable(snapshotOf(date), date, kind);
	}

	public void assertManageable(AvailabilitySnapshot snap, LocalDate date, SlotKind kind) {
		check(snap, date, kind, false, "확정할 날짜와 시간대를 골라 주세요.");
	}

	private void check(AvailabilitySnapshot snap, LocalDate date, SlotKind kind,
			boolean applyRange, String emptyMessage) {
		if (date == null || kind == null) {
			throw new BookingNotAvailableException(date, kind, emptyMessage);
		}
		if (!applyRange && date.isBefore(snap.today())) {
			throw new BookingNotAvailableException(date, kind, "지난 날짜로는 확정할 수 없습니다.");
		}
		for (SlotKind half : kind.halves()) {
			SlotState state = snap.state(date, half, applyRange);
			if (!state.isBookable()) {
				throw new BookingNotAvailableException(date, kind, message(date, half, state));
			}
		}
	}

	/* ── 한 칸만 물을 때 ───────────────────────────────────────── */

	/** 한 칸의 상태. 날짜 하나만 볼 때 쓴다 */
	public SlotState stateOf(LocalDate date, SlotKind half) {
		return snapshotOf(date).state(date, half, true);
	}

	/**
	 * 그 칸에서 아직 비어 있는 가장 작은 순번. 없으면 비어 있다.
	 *
	 * 이 값을 얻고 넣는 사이에 다른 요청이 끼어들 수 있으므로,
	 * 마지막 방어선은 analysis_booking_slot 의 유니크 제약이다.
	 */
	public OptionalInt freeSeq(LocalDate date, SlotKind half) {
		return freeSeq(snapshotOf(date), date, half);
	}

	public OptionalInt freeSeq(AvailabilitySnapshot snap, LocalDate date, SlotKind half) {
		int seq = snap.freeSeq(date, half);
		return seq < 0 ? OptionalInt.empty() : OptionalInt.of(seq);
	}

	/* ── 영업일 ────────────────────────────────────────────────── */

	/**
	 * 오늘부터 영업일 lead 일 뒤의 날짜. 이 날부터 신청할 수 있다.
	 *
	 * 영업일은 주말도 아니고 종일 휴무도 아닌 날이다.
	 * 반일만 닫힌 날은 영업일로 센다 — 그 날 다른 반쪽은 일하기 때문이다.
	 */
	public LocalDate earliestBookableDate() {
		return earliestBookableDate(settingService.get(), today(), settingService.holidays());
	}

	private LocalDate earliestBookableDate(AnalysisSetting setting, LocalDate today, List<Holiday> holidays) {
		int lead = Math.max(0, setting.getLeadBusinessDays());
		if (lead == 0) {
			return today;
		}

		Set<LocalDate> closedDays = new HashSet<>();
		for (Holiday holiday : holidays) {
			if (holiday.closesWholeDay()) {
				closedDays.add(holiday.date());
			}
		}

		// 휴무가 아무리 많아도 lead*3 + 14 일 안에서 끝난다
		LocalDate limit = today.plusDays((long) lead * 3 + 14);
		LocalDate date = today;
		int counted = 0;
		while (counted < lead) {
			date = date.plusDays(1);
			if (!AvailabilitySnapshot.isWeekend(date) && !closedDays.contains(date)) {
				counted++;
			}
			if (date.isAfter(limit)) {
				break;
			}
		}
		return date;
	}

	/* ── 내부 ──────────────────────────────────────────────────── */

	private Map<LocalDate, List<Holiday>> groupHolidays(List<Holiday> rows) {
		Map<LocalDate, List<Holiday>> map = new HashMap<>();
		for (Holiday row : rows) {
			map.computeIfAbsent(row.date(), key -> new ArrayList<>()).add(row);
		}
		return map;
	}

	private String message(LocalDate date, SlotKind half, SlotState state) {
		String when = date + " " + half.getKoLabel();
		return switch (state) {
			case FULL -> when + " 은 이미 예약된 시간입니다.";
			case HOLIDAY -> when + " 은 휴무입니다.";
			case OUT_OF_RANGE -> when + " 은 신청 가능 기간이 아닙니다.";
			default -> when + " 은 예약할 수 없습니다.";
		};
	}
}
