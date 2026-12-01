package com.dev.BionLifeScienceWeb.controller.booking;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.dev.BionLifeScienceWeb.model.Member;
import com.dev.BionLifeScienceWeb.exception.BookingException;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisBooking;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.BookingStatus;
import com.dev.BionLifeScienceWeb.model.booking.BookingType;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingHistoryRepository;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingRepository;
import com.dev.BionLifeScienceWeb.service.booking.BookingAvailabilityService;
import com.dev.BionLifeScienceWeb.service.booking.BookingIcalAccess;
import com.dev.BionLifeScienceWeb.service.booking.BookingService;
import com.dev.BionLifeScienceWeb.service.booking.BookingSettingService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 관리자 예약 관리. 기획 보고서 §6.
 *
 * 주소는 전부 `/admin/booking/...` 이다. 첫 칸이 booking 이라
 * AdminMenu 에 한 항목만 넣으면 하위 화면과 동작 주소까지 모두 권한이 걸린다 (CLAUDE.md §11).
 *
 * **값을 바꾸는 동작은 전부 POST 다.** GET 으로 바꾸면 주소만 열어도 상태가 바뀌고,
 * 브라우저 미리 가져오기나 크롤러가 눌러 버릴 수 있다 (2026-11-23 보안 점검에서 정리한 규칙).
 */
@Slf4j
@Controller
@RequestMapping("/admin/booking")
@RequiredArgsConstructor
public class BookingAdminController {

	private static final int PAGE_SIZE = 20;

	private final BookingService bookingService;
	private final BookingSettingService settingService;
	private final BookingAvailabilityService availabilityService;
	private final BookingIcalAccess icalAccess;
	private final AnalysisBookingRepository bookingRepository;
	private final AnalysisBookingHistoryRepository historyRepository;

	/* ── 목록 ────────────────────────────────────────────────────── */

	@GetMapping("/manager")
	public String manager(
			@RequestParam(required = false) String status,
			@RequestParam(required = false) String type,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
			@RequestParam(required = false) String keyword,
			@RequestParam(defaultValue = "0") int page,
			Model model) {

		String searchWord = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
		LocalDateTime fromAt = from == null ? null : from.atStartOfDay();
		LocalDateTime toAt = to == null ? null : to.atTime(LocalTime.MAX);

		// 쿼리 안에 ORDER BY 가 있으므로 Pageable 에 정렬을 넣지 않는다
		// 예약번호(BK20261130-0081)로도 찾을 수 있게 아이디를 뽑아 함께 넘긴다
		Long searchId = AnalysisBooking.idFromBookingNo(searchWord);

		Page<AnalysisBooking> rows = bookingRepository.search(
				BookingStatus.of(status), BookingType.of(type), fromAt, toAt, searchWord, searchId,
				PageRequest.of(Math.max(0, page), PAGE_SIZE));

		model.addAttribute("rows", rows);
		model.addAttribute("statuses", BookingStatus.values());
		model.addAttribute("types", BookingType.values());
		model.addAttribute("status", status);
		model.addAttribute("type", type);
		model.addAttribute("from", from);
		model.addAttribute("to", to);
		model.addAttribute("keyword", searchWord);
		model.addAttribute("openCount", bookingRepository.countByStatus(BookingStatus.RECEIVED));
		return "admin/booking/bookingManager";
	}

	/* ── 상세 ────────────────────────────────────────────────────── */

	@GetMapping("/detail/{id}")
	public String detail(@PathVariable Long id, Model model) {
		AnalysisBooking booking = bookingRepository.findById(id).orElse(null);
		if (booking == null) {
			return "redirect:/admin/booking/manager";
		}

		model.addAttribute("booking", booking);
		model.addAttribute("histories", historyRepository.findByBooking_BookingIdOrderByHistoryIdAsc(id));
		model.addAttribute("slotKinds", SlotKind.values());
		model.addAttribute("nextStatuses", new BookingStatus[] {
				BookingStatus.REVIEWING, BookingStatus.QUOTED,
				BookingStatus.SAMPLE_RECEIVED, BookingStatus.MEASURED, BookingStatus.REPORTED });
		model.addAttribute("today", availabilityService.today());
		model.addAttribute("setting", settingService.get());
		return "admin/booking/bookingDetail";
	}

	/* ── 상태 전이 ───────────────────────────────────────────────── */

	@PostMapping("/approve")
	public String approve(@RequestParam Long bookingId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
			@RequestParam(required = false) String slot,
			RedirectAttributes redirect) {
		return run(redirect, bookingId, "확정했습니다.",
				() -> bookingService.approve(bookingId, date, SlotKind.of(slot), adminId()));
	}

	@PostMapping("/reschedule")
	public String reschedule(@RequestParam Long bookingId,
			@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
			@RequestParam(required = false) String slot,
			RedirectAttributes redirect) {
		return run(redirect, bookingId, "일정을 바꿨습니다.",
				() -> bookingService.reschedule(bookingId, date, SlotKind.of(slot), adminId()));
	}

	@PostMapping("/reject")
	public String reject(@RequestParam Long bookingId, @RequestParam(required = false) String reason,
			RedirectAttributes redirect) {
		return run(redirect, bookingId, "반려했습니다.",
				() -> bookingService.reject(bookingId, reason, adminId()));
	}

	@PostMapping("/cancel")
	public String cancel(@RequestParam Long bookingId, @RequestParam(required = false) String reason,
			RedirectAttributes redirect) {
		return run(redirect, bookingId, "취소했습니다.",
				() -> bookingService.cancel(bookingId, reason, adminId()));
	}

	@PostMapping("/status")
	public String status(@RequestParam Long bookingId, @RequestParam String to,
			@RequestParam(required = false) String note, RedirectAttributes redirect) {
		return run(redirect, bookingId, "상태를 바꿨습니다.",
				() -> bookingService.moveTo(bookingId, BookingStatus.of(to), note, adminId()));
	}

	@PostMapping("/memo")
	public String memo(@RequestParam Long bookingId, @RequestParam(required = false) String memo,
			RedirectAttributes redirect) {
		return run(redirect, bookingId, "메모를 저장했습니다.",
				() -> bookingService.saveMemo(bookingId, memo));
	}

	/* ── 설정 ────────────────────────────────────────────────────── */

	@GetMapping("/setting")
	public String setting(Model model) {
		model.addAttribute("setting", settingService.get());
		model.addAttribute("holidays", settingService.upcomingHolidays(availabilityService.today().minusDays(30)));
		model.addAttribute("slotKinds", SlotKind.values());
		model.addAttribute("icalUrl", icalAccess.subscriptionUrl());
		model.addAttribute("icalConfigured", icalAccess.isConfigured());
		model.addAttribute("icalFromEnv", icalAccess.isFromEnvironment());
		model.addAttribute("thisMonth", YearMonth.from(availabilityService.today()).toString());
		return "admin/booking/bookingSetting";
	}

	@PostMapping("/setting")
	public String saveSetting(@ModelAttribute AnalysisSetting form, RedirectAttributes redirect) {
		try {
			settingService.save(form, adminId());
			redirect.addFlashAttribute("bookingMessage", "설정을 저장했습니다.");
		} catch (RuntimeException e) {
			log.error("예약 설정 저장 실패", e);
			redirect.addFlashAttribute("bookingError", "설정을 저장하지 못했습니다.");
		}
		return "redirect:/admin/booking/setting";
	}

	/**
	 * 구독 주소를 새로 만든다.
	 * ⚠️ 옛 주소는 그 자리에서 죽는다. 화면에서 한 번 더 물어본 뒤 들어온다.
	 */
	@PostMapping("/ical/regenerate")
	public String regenerateIcal(RedirectAttributes redirect) {
		try {
			icalAccess.regenerate();
			redirect.addFlashAttribute("bookingMessage",
					"새 구독 주소를 만들었습니다. 구독 중인 분들은 모두 새 주소로 다시 등록해야 합니다.");
		} catch (RuntimeException e) {
			log.error("iCal 토큰 발급 실패", e);
			redirect.addFlashAttribute("bookingError", "구독 주소를 만들지 못했습니다.");
		}
		return "redirect:/admin/booking/setting";
	}

	/** 구독을 닫는다 */
	@PostMapping("/ical/revoke")
	public String revokeIcal(RedirectAttributes redirect) {
		icalAccess.revoke();
		redirect.addFlashAttribute("bookingMessage", "구독 주소를 닫았습니다. 이제 아무도 열 수 없습니다.");
		return "redirect:/admin/booking/setting";
	}

	@PostMapping("/holiday")
	public String addHoliday(
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate holidayDate,
			@RequestParam(defaultValue = "FULL_DAY") String half,
			@RequestParam(required = false) String reason,
			RedirectAttributes redirect) {
		try {
			settingService.addHoliday(holidayDate, SlotKind.of(half),
					reason == null || reason.isBlank() ? null : reason.trim());
			redirect.addFlashAttribute("bookingMessage", "휴무일을 넣었습니다.");
		} catch (RuntimeException e) {
			log.error("휴무일 저장 실패", e);
			redirect.addFlashAttribute("bookingError", "휴무일을 넣지 못했습니다.");
		}
		return "redirect:/admin/booking/setting";
	}

	@PostMapping("/holiday/delete")
	public String deleteHoliday(
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate holidayDate,
			@RequestParam String half,
			RedirectAttributes redirect) {
		settingService.removeHoliday(holidayDate, SlotKind.of(half));
		redirect.addFlashAttribute("bookingMessage", "휴무일을 지웠습니다.");
		return "redirect:/admin/booking/setting";
	}

	/* ── 내부 ────────────────────────────────────────────────────── */

	/**
	 * 상태를 바꾸는 동작이 모두 같은 모양이라 한 군데로 모았다.
	 * 실패 문구는 서비스가 만든 사람이 읽을 수 있는 문장을 그대로 쓴다.
	 */
	private String run(RedirectAttributes redirect, Long bookingId, String okMessage, Runnable action) {
		try {
			action.run();
			redirect.addFlashAttribute("bookingMessage", okMessage);
		} catch (BookingException e) {
			redirect.addFlashAttribute("bookingError", e.getMessage());
		} catch (RuntimeException e) {
			log.error("예약 처리 실패. bookingId={}", bookingId, e);
			redirect.addFlashAttribute("bookingError", "처리하지 못했습니다. 잠시 후 다시 시도해 주세요.");
		}
		return "redirect:/admin/booking/detail/" + bookingId;
	}

	private String adminId() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null) {
			return null;
		}
		Object principal = authentication.getPrincipal();
		if (principal instanceof Member member) {
			return member.getUsername();
		}
		if (principal instanceof UserDetails details) {
			return details.getUsername();
		}
		String name = authentication.getName();
		return name != null && name.length() > 100 ? name.substring(0, 100) : name;
	}
}
