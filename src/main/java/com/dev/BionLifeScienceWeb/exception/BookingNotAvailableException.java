package com.dev.BionLifeScienceWeb.exception;

import java.time.LocalDate;

import com.dev.BionLifeScienceWeb.model.booking.SlotKind;

/**
 * 그 날짜·칸으로는 예약할 수 없다. 달력이 막아도 POST 는 막지 않으므로
 * 제출과 승인 때 서버가 다시 보고 이 예외를 던진다 (기획 보고서 §5).
 */
public class BookingNotAvailableException extends BookingException {

	private static final long serialVersionUID = 1L;

	private final LocalDate date;
	private final SlotKind kind;

	public BookingNotAvailableException(LocalDate date, SlotKind kind, String message) {
		super(message);
		this.date = date;
		this.kind = kind;
	}

	public LocalDate getDate() {
		return date;
	}

	public SlotKind getKind() {
		return kind;
	}
}
