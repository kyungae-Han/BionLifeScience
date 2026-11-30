package com.dev.BionLifeScienceWeb.controller.booking;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.dev.BionLifeScienceWeb.dto.booking.BookingForm;
import com.dev.BionLifeScienceWeb.dto.booking.DaySlots;
import com.dev.BionLifeScienceWeb.dto.booking.PriceBreakdown;
import com.dev.BionLifeScienceWeb.exception.BookingException;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisBooking;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.BookingType;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingRepository;
import com.dev.BionLifeScienceWeb.service.booking.BookingAvailabilityService;
import com.dev.BionLifeScienceWeb.service.booking.BookingPriceService;
import com.dev.BionLifeScienceWeb.service.booking.BookingService;
import com.dev.BionLifeScienceWeb.service.booking.BookingSettingService;
import com.dev.BionLifeScienceWeb.service.booking.EmailVerificationService;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 고객 예약 신청. 기획 보고서 §4.
 *
 * 로그인 없이 쓴다. 화면은 한 장이고 JS 가 5단계를 오간다.
 * 서버 왕복은 세 군데뿐이다 — 달력, 이메일 인증, 금액 미리보기. 제출은 마지막 한 번이다.
 *
 * 돌려주는 JSON 에는 **예약자 정보를 담지 않는다.** 달력은 로그인 없이 열린다.
 */
@Slf4j
@Controller
@RequestMapping("/analysis-service/booking")
@RequiredArgsConstructor
public class BookingController {

	private final BookingService bookingService;
	private final BookingAvailabilityService availabilityService;
	private final BookingPriceService priceService;
	private final BookingSettingService settingService;
	private final EmailVerificationService verificationService;
	private final AnalysisBookingRepository bookingRepository;

	/* ── 화면 ────────────────────────────────────────────────────── */

	@GetMapping
	public String form(Model model, @ModelAttribute("bookingForm") BookingForm bookingForm) {
		AnalysisSetting setting = settingService.get();
		model.addAttribute("setting", setting);
		model.addAttribute("today", availabilityService.today());
		model.addAttribute("earliest", availabilityService.earliestBookableDate());
		model.addAttribute("latest", availabilityService.today().plusDays(setting.getMaxAheadDays()));
		model.addAttribute("types", BookingType.values());
		return "front/booking/bookingForm";
	}

	/**
	 * 예약 일정표. 신청하지 않고 일정만 보러 오는 화면이다.
	 *
	 * 달력은 신청 화면과 같은 /calendar 를 쓴다. 날짜를 고르는 기능이 없어 폼이 없다.
	 */
	@GetMapping("/schedule")
	public String schedule(Model model) {
		AnalysisSetting setting = settingService.get();
		model.addAttribute("setting", setting);
		model.addAttribute("today", availabilityService.today());
		model.addAttribute("earliest", availabilityService.earliestBookableDate());
		model.addAttribute("latest", availabilityService.today().plusDays(setting.getMaxAheadDays()));
		return "front/booking/bookingSchedule";
	}

	/**
	 * 요금 안내.
	 *
	 * embed=1 이면 **조각만** 내준다. 신청 화면의 모달이 그것을 받아 넣는다.
	 * iframe 을 쓰지 않는 이유는 시큐리티가 X-Frame-Options 를 DENY 로 보내기 때문이다.
	 * 그 헤더는 클릭재킹을 막는 것이라 모달 하나 때문에 풀지 않는다.
	 */
	@GetMapping("/pricing")
	public String pricing(@RequestParam(required = false) String embed, Model model) {
		model.addAttribute("setting", settingService.get());
		boolean fragment = embed != null && !embed.isBlank();
		model.addAttribute("embed", fragment);
		return fragment ? "front/booking/bookingPricing :: content" : "front/booking/bookingPricing";
	}

	@GetMapping("/done")
	public String done(@RequestParam(required = false) String no, Model model) {
		// 예약번호는 컬럼이 아니라 아이디로 만든 값이다. 번호에서 아이디를 뽑아 찾고,
		// 다시 만들어 본 번호가 입력과 같을 때만 보여 준다.
		// 안 그러면 BK00000000-0081 같은 아무 날짜로도 81번이 열린다
		Long id = AnalysisBooking.idFromBookingNo(no);
		AnalysisBooking booking = id == null ? null : bookingRepository.findById(id)
				.filter(b -> no.equalsIgnoreCase(b.getBookingNo()))
				.orElse(null);
		// 예약번호만으로 열리는 화면이라 신청자 정보는 내려보내지 않는다.
		// 접수되었다는 것과 번호만 보여 준다
		model.addAttribute("bookingNo", booking == null ? null : booking.getBookingNo());
		model.addAttribute("bookingType", booking == null ? null : booking.getBookingType());
		return "front/booking/bookingDone";
	}

	/* ── 달력 ────────────────────────────────────────────────────── */

	@GetMapping("/calendar")
	@ResponseBody
	public ResponseEntity<?> calendar(@RequestParam(required = false) String month) {
		YearMonth target;
		try {
			target = month == null || month.isBlank()
					? YearMonth.from(availabilityService.today())
					: YearMonth.parse(month);
		} catch (DateTimeParseException e) {
			return ResponseEntity.badRequest().body(Map.of("message", "달을 YYYY-MM 으로 보내 주세요."));
		}

		// 너무 먼 달을 물어보는 것은 받지 않는다. 한 번에 한 달치만 그린다
		YearMonth now = YearMonth.from(availabilityService.today());
		if (target.isBefore(now.minusMonths(1)) || target.isAfter(now.plusMonths(13))) {
			return ResponseEntity.badRequest().body(Map.of("message", "조회할 수 있는 기간이 아닙니다."));
		}

		List<DaySlots> days = availabilityService.monthView(target);
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("month", target.toString());
		body.put("earliest", availabilityService.earliestBookableDate().toString());
		body.put("days", days);
		return ResponseEntity.ok(body);
	}

	/* ── 이메일 인증 ─────────────────────────────────────────────── */

	@PostMapping("/verify/send")
	@ResponseBody
	public ResponseEntity<?> sendCode(@RequestParam String email, HttpServletRequest request) {
		try {
			verificationService.sendCode(email, clientIp(request));
			return ResponseEntity.ok(Map.of("ok", true,
					"message", "인증번호를 보냈습니다. 메일함을 확인해 주세요."));
		} catch (BookingException e) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", e.getMessage()));
		}
	}

	@PostMapping("/verify/check")
	@ResponseBody
	public ResponseEntity<?> checkCode(@RequestParam String email, @RequestParam String code) {
		try {
			String token = verificationService.verify(email, code);
			return ResponseEntity.ok(Map.of("ok", true, "token", token, "message", "인증되었습니다."));
		} catch (BookingException e) {
			return ResponseEntity.badRequest().body(Map.of("ok", false, "message", e.getMessage()));
		}
	}

	/* ── 금액 미리보기 ───────────────────────────────────────────── */

	/**
	 * 화면이 값을 바꿀 때마다 부른다.
	 *
	 * 이 응답을 저장하지 않는다. 제출 때 서버가 같은 계산을 다시 해서 그 값을 저장한다 —
	 * 화면이 보낸 금액을 믿지 않는다.
	 */
	@PostMapping("/quote")
	@ResponseBody
	public ResponseEntity<?> quote(@RequestParam String bookingType,
			@RequestParam(defaultValue = "0") int sampleCount,
			@RequestParam(defaultValue = "0") int extraPointSets,
			@RequestParam(defaultValue = "0") int visit4hCount,
			@RequestParam(defaultValue = "0") int visit8hCount,
			@RequestParam(defaultValue = "0") int reportCount) {

		BookingType type = BookingType.of(bookingType);
		if (type == null) {
			return ResponseEntity.badRequest().body(Map.of("message", "신청 유형을 골라 주세요."));
		}

		PriceBreakdown quote = priceService.quote(type, sampleCount, extraPointSets,
				visit4hCount, visit8hCount, reportCount);

		Map<String, Object> body = new LinkedHashMap<>();
		body.put("lines", quote.lines());
		body.put("subtotal", quote.subtotal());
		body.put("vat", quote.vat());
		body.put("total", quote.total());
		// 긴급 할증은 계산에 들어가지 않는다. 문구만 함께 내려보낸다
		body.put("urgentGuide", settingService.urgentGuide());
		body.put("vatGuide", settingService.vatGuide());
		body.put("jigGuide", settingService.jigGuide());
		return ResponseEntity.ok(body);
	}

	/* ── 제출 ────────────────────────────────────────────────────── */

	@PostMapping
	public String submit(@ModelAttribute("bookingForm") BookingForm form,
			HttpServletRequest request, RedirectAttributes redirect) {
		try {
			Long id = bookingService.receive(form, clientIp(request));
			String no = bookingRepository.findById(id).map(AnalysisBooking::getBookingNo).orElse("");
			return "redirect:/analysis-service/booking/done?no=" + no;

		} catch (BookingException e) {
			// 메시지는 사람이 읽을 수 있는 문장이다. 내부 정보를 담지 않는다
			redirect.addFlashAttribute("bookingError", e.getMessage());
			return "redirect:/analysis-service/booking";

		} catch (RuntimeException e) {
			log.error("예약 접수 중 예상하지 못한 오류", e);
			redirect.addFlashAttribute("bookingError", "신청을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.");
			return "redirect:/analysis-service/booking";
		}
	}

	/* ── 내부 ────────────────────────────────────────────────────── */

	/** 화면에서 쓰는 칸 목록. 템플릿이 enum 을 직접 열거하지 않게 모델로 넘긴다 */
	@ModelAttribute("slotKinds")
	public SlotKind[] slotKinds() {
		return SlotKind.values();
	}

	/**
	 * 발송 폭주 차단이 세는 주소. 프록시(nginx)를 거치므로 전달 헤더를 먼저 본다.
	 * RateLimitInterceptor 와 같은 순서다.
	 */
	private String clientIp(HttpServletRequest request) {
		String[] headers = { "X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP", "WL-Proxy-Client-IP" };
		for (String header : headers) {
			String value = request.getHeader(header);
			if (value != null && !value.isEmpty() && !"unknown".equalsIgnoreCase(value)) {
				String first = value.split(",")[0].trim();
				return first.length() > 45 ? first.substring(0, 45) : first;
			}
		}
		String remote = request.getRemoteAddr();
		return remote == null || remote.length() <= 45 ? remote : remote.substring(0, 45);
	}
}
