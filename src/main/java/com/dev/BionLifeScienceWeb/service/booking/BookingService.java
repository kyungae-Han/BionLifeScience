package com.dev.BionLifeScienceWeb.service.booking;

import java.time.LocalDate;
import java.util.List;
import java.util.OptionalInt;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dev.BionLifeScienceWeb.dto.booking.AvailabilitySnapshot;
import com.dev.BionLifeScienceWeb.dto.booking.BookingForm;
import com.dev.BionLifeScienceWeb.dto.booking.PriceBreakdown;
import com.dev.BionLifeScienceWeb.exception.BookingException;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisBooking;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisBookingHistory;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisBookingSlot;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.BookingStatus;
import com.dev.BionLifeScienceWeb.model.booking.BookingType;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingHistoryRepository;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingRepository;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingSlotRepository;

import lombok.RequiredArgsConstructor;

/**
 * 예약 접수와 상태 전이. 기획 보고서 §4·§6.
 *
 * 이 클래스가 지키는 것:
 * - 제출 때 **서버가 다시 본다** — 인증 토큰, 희망일의 가능 여부, 동의, 금액 재계산
 * - 금액은 화면에서 온 값을 쓰지 않는다
 * - 같은 요청이 두 번 와도 한 건만 들어간다 (멱등 키)
 * - 슬롯 점유는 **확정 시점에만** 생긴다
 * - 점유 행 삽입·삭제는 상태 변경과 같은 트랜잭션 안에서 한다
 * - 메일·알림은 커밋 뒤에 이벤트로 나간다. 발송 실패가 예약을 되돌리지 않는다
 *
 * **DB 에는 최종 데이터만 넣는다.** 메모리로 끝낼 검사를 먼저 다 하고 INSERT 는 한 번이다.
 * 예약번호도 임시값을 넣었다 덮지 않고 아이디로 만들어 쓴다.
 *
 * 챗봇을 나중에 붙일 때 Function Calling 이 그대로 부를 수 있도록
 * 접수·조회를 화면과 분리해 이 서비스의 메서드로 두었다 (보고서 §7).
 */
@Service
@RequiredArgsConstructor
public class BookingService {

	private final AnalysisBookingRepository bookingRepository;
	private final AnalysisBookingSlotRepository slotRepository;
	private final AnalysisBookingHistoryRepository historyRepository;
	private final BookingAvailabilityService availabilityService;
	private final BookingPriceService priceService;
	private final BookingSettingService settingService;
	private final EmailVerificationService verificationService;
	private final ApplicationEventPublisher events;

	/* ================================================================
	 * 고객 접수
	 * ================================================================ */

	/**
	 * 신청을 접수한다. 돌려주는 것은 예약 아이디다.
	 *
	 * 접수는 접수일 뿐이고 일정을 막지 않는다. 확정은 담당자가 승인해야 한다 (보고서 §4).
	 *
	 * 순서가 중요하다. **메모리로 끝낼 검사를 먼저 하고**, DB 는 마지막에 친다.
	 */
	@Transactional
	public Long receive(BookingForm form, String clientIp) {
		AnalysisSetting setting = settingService.get();
		if (!setting.isBookingEnabled()) {
			throw new BookingException("지금은 온라인 신청을 받지 않습니다. 전화나 메일로 문의해 주세요.");
		}

		// ── 1단계: 쿼리 없이 볼 수 있는 것부터 ──────────────────────
		BookingType type = BookingType.of(form.getBookingType());
		if (type == null) {
			throw new BookingException("신청 유형을 골라 주세요.");
		}
		if (!form.isPrivacyAgree()) {
			throw new BookingException("개인정보 수집·이용에 동의해 주셔야 신청할 수 있습니다.");
		}

		String email = trim(form.getEmail(), 255);
		String company = trim(form.getCompanyName(), 200);
		String name = trim(form.getApplicantName(), 100);
		String phone = trim(form.getPhone(), 40);
		if (email == null || company == null || name == null || phone == null) {
			throw new BookingException("회사명·이름·연락처·이메일을 모두 입력해 주세요.");
		}

		AnalysisBooking booking = new AnalysisBooking();
		booking.setBookingType(type);
		booking.setStatus(BookingStatus.RECEIVED);
		booking.setCompanyName(company);
		booking.setApplicantName(name);
		booking.setPhone(phone);
		booking.setEmail(email);
		booking.setPrivacyAgreeYn("Y");
		booking.setUrgentYn(form.isUrgent() ? "Y" : "N");
		booking.setSampleNote(trim(form.getSampleNote(), 2000));
		booking.setClientIp(clientIp);

		booking.setSampleCount(Math.max(0, form.getSampleCount()));
		booking.setExtraPointSets(Math.max(0, form.getExtraPointSets()));
		booking.setVisit4hCount(Math.max(0, form.getVisit4hCount()));
		booking.setVisit8hCount(Math.max(0, form.getVisit8hCount()));
		booking.setReportCount(Math.max(0, form.getReportCount()));

		// ── 2단계: 일정. 방문이면 가능 여부를 한 번 떠 와서 본다 ──────
		if (type == BookingType.SHIP) {
			applyShipSchedule(booking, form, setting);
		} else {
			applyVisitSchedule(booking, form);
		}

		// 금액은 화면에서 온 값을 쓰지 않고 지금 다시 계산한다
		PriceBreakdown quote = priceService.quote(type,
				booking.getSampleCount(), booking.getExtraPointSets(),
				booking.getVisit4hCount(), booking.getVisit8hCount(), booking.getReportCount());
		booking.setQuoteSubtotal(quote.subtotal());
		booking.setQuoteVat(quote.vat());
		booking.setQuoteTotal(quote.total());

		// ── 3단계: 같은 요청이 두 번 왔는지 ───────────────────────
		String idemKey = trim(form.getIdempotencyKey(), 64);
		if (idemKey != null) {
			AnalysisBooking already = bookingRepository.findByIdempotencyKey(idemKey).orElse(null);
			if (already != null) {
				return already.getBookingId();
			}
			booking.setIdempotencyKey(idemKey);
		}

		// ── 4단계: 인증 토큰을 잡는다 ─────────────────────────────
		// 폼을 거치지 않고 바로 POST 하면 인증을 건너뛸 수 있다. 여기서 막는다 (보고서 §4).
		// 커밋되면 소모되고, 뒤에서 롤백되면 풀려 고객이 다시 낼 수 있다
		verificationService.consume(email, form.getVerifyToken());

		// ── 5단계: 저장 ──────────────────────────────────────────
		AnalysisBooking saved = bookingRepository.save(booking);

		// 신청하는 순간 칸을 잡는다. 담당자가 승인할 때까지 기다리면
		// 그 사이에 다른 사람이 같은 칸을 신청할 수 있다 (2026-11-30 결정).
		// 반려·취소하면 풀린다.
		if (saved.getWishDate() != null && saved.getWishSlot() != null) {
			takeSlots(saved, saved.getWishDate(), saved.getWishSlot());
		}

		writeHistory(saved, null, BookingStatus.RECEIVED, "온라인 신청 접수", null);
		publish(saved, null, BookingStatus.RECEIVED, null, false);

		return saved.getBookingId();
	}

	private void applyShipSchedule(AnalysisBooking booking, BookingForm form, AnalysisSetting setting) {
		if (booking.getSampleCount() < 1) {
			throw new BookingException("시료 수를 1개 이상 입력해 주세요.");
		}
		LocalDate shipDate = form.getShipDate();
		if (shipDate == null) {
			throw new BookingException("발송 예정일을 골라 주세요.");
		}
		LocalDate today = availabilityService.today();
		if (shipDate.isBefore(today)) {
			throw new BookingException("발송 예정일은 오늘 이후로 골라 주세요.");
		}
		if (shipDate.isAfter(today.plusDays(setting.getMaxAheadDays()))) {
			throw new BookingException("발송 예정일은 " + setting.getMaxAheadDays() + "일 이내로 골라 주세요.");
		}
		booking.setShipDate(shipDate);
	}

	private void applyVisitSchedule(AnalysisBooking booking, BookingForm form) {
		if (booking.getVisit4hCount() + booking.getVisit8hCount() < 1) {
			throw new BookingException("방문 측정 시간(4시간 또는 8시간)을 골라 주세요.");
		}

		List<String> dates = form.getWishDates();
		List<String> slots = form.getWishSlots();
		if (dates == null || dates.isEmpty()) {
			throw new BookingException("희망 일정을 골라 주세요.");
		}
		if (dates.size() > 1) {
			throw new BookingException("희망 일정은 한 개만 고를 수 있습니다.");
		}

		LocalDate date = parseDate(dates.get(0));
		SlotKind kind = SlotKind.of(slots != null && !slots.isEmpty() ? slots.get(0) : null);
		if (date == null || kind == null) {
			throw new BookingException("희망 날짜와 시간대를 함께 골라 주세요.");
		}
		assertKindFitsDuration(booking, kind);

		// 달력이 막아도 POST 는 막지 않는다. 지난 날짜·휴무일·기간 밖을 여기서 다시 거른다.
		// 구간을 한 번만 떠 온다 (쿼리 1)
		availabilityService.assertBookable(availabilityService.snapshotOf(date), date, kind);

		booking.setWishDate(date);
		booking.setWishSlot(kind);
	}

	/**
	 * 고른 측정 시간과 희망 칸이 맞는지.
	 *
	 * 8시간 측정은 오전과 오후를 함께 쓰므로 종일이어야 하고,
	 * 4시간 측정은 반일 한 칸이면 된다. 화면에서도 막지만 POST 는 막지 않으므로 여기서 다시 본다.
	 */
	private void assertKindFitsDuration(AnalysisBooking booking, SlotKind kind) {
		boolean hasHalf = booking.getVisit4hCount() > 0;
		boolean hasFull = booking.getVisit8hCount() > 0;

		if (kind == SlotKind.FULL_DAY && !hasFull) {
			throw new BookingException("종일 일정은 8시간 측정에만 고를 수 있습니다. 4시간은 오전 또는 오후를 골라 주세요.");
		}
		if (kind != SlotKind.FULL_DAY && !hasHalf) {
			throw new BookingException("8시간 측정은 종일로 고르셔야 합니다. 오전·오후 한 칸으로는 8시간을 쓸 수 없습니다.");
		}
	}

	/* ================================================================
	 * 관리자 상태 전이 (보고서 §6)
	 * ================================================================ */

	/**
	 * 승인해 확정한다. 이 시점에 처음으로 캘린더 칸을 점유한다.
	 *
	 * 방문 유형은 날짜와 칸이 반드시 있어야 한다. 발송 유형은 캘린더를 쓰지 않으므로
	 * 날짜만 기록하고 칸은 잡지 않는다.
	 */
	@Transactional
	public void approve(Long bookingId, LocalDate date, SlotKind kind, String adminId) {
		AnalysisBooking booking = load(bookingId);
		BookingStatus from = booking.getStatus();

		if (from.isClosed()) {
			throw new BookingException("이미 " + from.getKoLabel() + " 된 건은 승인할 수 없습니다.");
		}
		if (from.holdsSlot()) {
			throw new BookingException("이미 확정된 건입니다. 일정 변경을 쓰세요.");
		}

		occupy(booking, date, kind);
		booking.setStatus(BookingStatus.CONFIRMED);
		bookingRepository.save(booking);

		writeHistory(booking, from, BookingStatus.CONFIRMED, scheduleText(booking), adminId);
		publish(booking, from, BookingStatus.CONFIRMED, null, false);
	}

	/** 일정을 바꾼다. 옛 점유를 풀고 새 칸을 잡는다. 아이디가 그대로라 iCal UID 가 바뀌지 않는다 */
	@Transactional
	public void reschedule(Long bookingId, LocalDate date, SlotKind kind, String adminId) {
		AnalysisBooking booking = load(bookingId);
		BookingStatus from = booking.getStatus();
		if (from.isClosed()) {
			throw new BookingException("이미 " + from.getKoLabel() + " 된 건은 일정을 바꿀 수 없습니다.");
		}

		occupy(booking, date, kind);
		if (!from.holdsSlot()) {
			booking.setStatus(BookingStatus.CONFIRMED);
		}
		bookingRepository.save(booking);

		writeHistory(booking, from, booking.getStatus(), "일정 변경 " + scheduleText(booking), adminId);
		publish(booking, from, booking.getStatus(), scheduleText(booking), true);
	}

	/** 반려한다. 확정 전에만 할 수 있고 사유를 남긴다 */
	@Transactional
	public void reject(Long bookingId, String reason, String adminId) {
		AnalysisBooking booking = load(bookingId);
		BookingStatus from = booking.getStatus();

		if (!from.isOpen()) {
			throw new BookingException("접수·검토·견적 단계에서만 반려할 수 있습니다. 확정된 건은 취소를 쓰세요.");
		}
		String text = requireReason(reason, "반려 사유를 적어 주세요.");

		// 접수할 때 잡아 둔 칸을 돌려준다. 안 풀면 반려한 날짜가 계속 막혀 있다
		slotRepository.deleteByBookingId(booking.getBookingId());

		booking.setStatus(BookingStatus.REJECTED);
		booking.setRejectReason(text);
		bookingRepository.save(booking);

		writeHistory(booking, from, BookingStatus.REJECTED, text, adminId);
		publish(booking, from, BookingStatus.REJECTED, text, false);
	}

	/** 취소한다. 어느 단계에서든 할 수 있고, 잡고 있던 칸을 풀어 준다 */
	@Transactional
	public void cancel(Long bookingId, String reason, String adminId) {
		AnalysisBooking booking = load(bookingId);
		BookingStatus from = booking.getStatus();

		if (from.isClosed()) {
			throw new BookingException("이미 " + from.getKoLabel() + " 된 건입니다.");
		}
		String text = requireReason(reason, "취소 사유를 적어 주세요.");

		slotRepository.deleteByBookingId(booking.getBookingId());

		booking.setStatus(BookingStatus.CANCELLED);
		booking.setCancelReason(text);
		bookingRepository.save(booking);

		writeHistory(booking, from, BookingStatus.CANCELLED, text, adminId);
		publish(booking, from, BookingStatus.CANCELLED, text, false);
	}

	/**
	 * 단순한 다음 단계로 옮긴다 (검토 중, 견적 안내, 시료 수령, 측정 완료, 결과 회신).
	 *
	 * 확정·반려·취소·일정 변경은 각자의 메서드가 있다. 그쪽은 점유나 사유를 함께 다뤄야 한다.
	 *
	 * note 는 신청자에게 나가는 안내 문구다. 견적·일정 안내(QUOTED) 메일이
	 * "담당자가 정한 일정과 금액" 을 적어야 하는데, 그 내용이 들어오는 자리가 여기뿐이다.
	 */
	@Transactional
	public void moveTo(Long bookingId, BookingStatus to, String note, String adminId) {
		if (to == null || to == BookingStatus.CONFIRMED || to == BookingStatus.REJECTED
				|| to == BookingStatus.CANCELLED) {
			throw new BookingException("이 상태는 전용 기능으로 바꿔 주세요.");
		}

		AnalysisBooking booking = load(bookingId);
		BookingStatus from = booking.getStatus();
		if (from.isClosed()) {
			throw new BookingException("이미 " + from.getKoLabel() + " 된 건입니다.");
		}
		if (from == to) {
			return;
		}
		if ((to.holdsSlot() || to == BookingStatus.REPORTED) && !from.holdsSlot()) {
			throw new BookingException("확정된 뒤에만 쓸 수 있는 단계입니다.");
		}

		String text = trim(note, 500);
		booking.setStatus(to);
		bookingRepository.save(booking);

		writeHistory(booking, from, to, text, adminId);
		publish(booking, from, to, text, false);
	}

	/** 담당자 메모. 상태를 바꾸지 않으므로 메일도 알림도 나가지 않는다 */
	@Transactional
	public void saveMemo(Long bookingId, String memo) {
		AnalysisBooking booking = load(bookingId);
		booking.setAdminMemo(trim(memo, 4000));
		bookingRepository.save(booking);
	}

	/* ================================================================
	 * 내부
	 * ================================================================ */

	/**
	 * 칸을 잡는다. 옛 점유를 먼저 풀어 일정 변경과 승인이 같은 길을 쓴다.
	 *
	 * 유니크 제약 위반은 두 관리자가 같은 순간에 같은 칸을 승인했다는 뜻이다.
	 * 응용 계층의 빈자리 검사와 실제 삽입 사이에는 늘 틈이 있으므로,
	 * 마지막 판단은 DB 에 맡기고 메시지만 사람이 읽을 수 있게 바꾼다.
	 */
	private void occupy(AnalysisBooking booking, LocalDate date, SlotKind kind) {
		// 발송도 장비를 쓴다. 장비가 한 대뿐이라 담당자가 고른 날짜·시간대를 그대로 막는다
		// (2026-11-30 결정). 신청 때는 막지 않는다 — 시료가 언제 도착할지 모르기 때문이다.
		if (date == null || kind == null) {
			throw new BookingException("확정할 날짜와 시간대를 골라 주세요.");
		}

		availabilityService.assertManageable(availabilityService.snapshotOf(date), date, kind);
		takeSlots(booking, date, kind);

		booking.setConfirmedDate(date);
		booking.setConfirmedSlot(kind);
	}

	/**
	 * 캘린더 칸만 잡는다. 확정 여부는 건드리지 않는다.
	 *
	 * 신청 접수와 승인이 모두 이 메서드를 탄다. 접수 때는 아직 확정이 아니므로
	 * confirmedDate / confirmedSlot 은 비워 둔 채로 칸만 들고 있는다.
	 */
	private void takeSlots(AnalysisBooking booking, LocalDate date, SlotKind kind) {
		slotRepository.deleteByBookingId(booking.getBookingId());
		slotRepository.flush();

		// 구간을 한 번 떠 와서 빈자리 찾기를 메모리에서 한다 (쿼리 1)
		AvailabilitySnapshot snap = availabilityService.snapshotOf(date);

		try {
			for (SlotKind half : kind.halves()) {
				OptionalInt seq = availabilityService.freeSeq(snap, date, half);
				if (seq.isEmpty()) {
					throw new BookingException(date + " " + half.getKoLabel() + " 은 이미 예약된 시간입니다.");
				}
				AnalysisBookingSlot slot = new AnalysisBookingSlot();
				slot.setSlotDate(date);
				slot.setSlotHalf(half);
				slot.setSlotSeq(seq.getAsInt());
				slot.setBooking(booking);
				slotRepository.save(slot);
			}
			slotRepository.flush();
		} catch (DataIntegrityViolationException e) {
			throw new BookingException(date + " " + kind.getKoLabel() + " 은 이미 예약된 시간입니다.", e);
		}
	}

	private void writeHistory(AnalysisBooking booking, BookingStatus from, BookingStatus to,
			String reason, String adminId) {
		AnalysisBookingHistory history = new AnalysisBookingHistory();
		history.setBooking(booking);
		history.setFromStatus(from);
		history.setToStatus(to);
		history.setReason(trim(reason, 500));
		history.setChangedBy(trim(adminId, 100));
		historyRepository.save(history);
	}

	/**
	 * 상태가 바뀌었다고 알린다.
	 *
	 * 메일·알림이 쓸 값을 **지금 담아 보낸다.** 커밋 뒤에 다시 읽으면 쿼리가 한 번 더 나가고,
	 * 지연 로딩 항목을 건드리면 세션이 닫혀 터진다.
	 */
	private void publish(AnalysisBooking booking, BookingStatus from, BookingStatus to,
			String reason, boolean rescheduled) {
		events.publishEvent(BookingStatusChangedEvent.of(booking, from, to, reason, rescheduled,
				settingService.urgentGuide()));
	}

	private AnalysisBooking load(Long bookingId) {
		return bookingRepository.findById(bookingId)
				.orElseThrow(() -> new BookingException("예약을 찾을 수 없습니다."));
	}

	private String scheduleText(AnalysisBooking booking) {
		if (booking.getConfirmedDate() == null) {
			return null;
		}
		String slot = booking.getConfirmedSlot() == null ? "" : " " + booking.getConfirmedSlot().getKoLabel();
		return booking.getConfirmedDate() + slot;
	}

	private String requireReason(String reason, String message) {
		String text = trim(reason, 500);
		if (text == null) {
			throw new BookingException(message);
		}
		return text;
	}

	/** yyyy-MM-dd 만 받는다. 형식이 다르면 null 이고 호출한 쪽이 거절한다 */
	private LocalDate parseDate(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(value.trim());
		} catch (java.time.format.DateTimeParseException e) {
			return null;
		}
	}

	private String trim(String value, int max) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		if (trimmed.isEmpty()) {
			return null;
		}
		return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
	}
}
