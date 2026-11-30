package com.dev.BionLifeScienceWeb.service.booking;

import java.time.LocalDate;

import com.dev.BionLifeScienceWeb.model.booking.AnalysisBooking;
import com.dev.BionLifeScienceWeb.model.booking.BookingStatus;
import com.dev.BionLifeScienceWeb.model.booking.BookingType;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;

/**
 * 예약 상태가 바뀌었다. 메일과 메신저 알림이 이것을 받는다.
 *
 * **커밋된 뒤에만** 받는다 (@TransactionalEventListener AFTER_COMMIT).
 * 그래서 발송 실패가 예약 저장을 되돌리지 않는다 (기획 보고서 §6·§8).
 *
 * 메일이 쓸 값을 **전부 담아 보낸다.** 받는 쪽이 예약을 다시 읽지 않게 하려는 것이다.
 * 커밋 뒤에는 트랜잭션이 없어 지연 로딩이 터지고, 다시 읽으면 쿼리가 한 번 더 나간다.
 *
 * rescheduled 가 true 면 상태는 그대로(확정)이고 일정만 바뀐 것이다.
 * 메일 문구가 "확정" 과 "일정 변경" 으로 달라야 해서 따로 들고 간다.
 */
public record BookingStatusChangedEvent(
		Long bookingId,
		String bookingNo,
		BookingStatus from,
		BookingStatus to,
		String reason,
		boolean rescheduled,

		/* 메일 본문이 쓰는 값 */
		BookingType bookingType,
		String applicantName,
		String companyName,
		String email,
		LocalDate shipDate,
		LocalDate confirmedDate,
		SlotKind confirmedSlot,
		long quoteSubtotal,
		boolean urgent,
		String urgentGuide) {

	public static BookingStatusChangedEvent of(AnalysisBooking booking, BookingStatus from,
			BookingStatus to, String reason, boolean rescheduled, String urgentGuide) {
		return new BookingStatusChangedEvent(
				booking.getBookingId(),
				booking.getBookingNo(),
				from,
				to,
				reason,
				rescheduled,
				booking.getBookingType(),
				booking.getApplicantName(),
				booking.getCompanyName(),
				booking.getEmail(),
				booking.getShipDate(),
				booking.getConfirmedDate(),
				booking.getConfirmedSlot(),
				booking.getQuoteSubtotal(),
				booking.isUrgent(),
				urgentGuide);
	}

	/** 확정 일정이 잡혀 있는지 */
	public boolean hasSchedule() {
		return confirmedDate != null;
	}
}
