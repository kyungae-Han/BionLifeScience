package com.dev.BionLifeScienceWeb.exception;

/**
 * 예약 처리를 멈추고 고객·관리자에게 그대로 보여 줄 수 있는 오류.
 *
 * 메시지는 화면에 그대로 나간다. 그래서 내부 정보(쿼리·토큰·이메일 전체)를 담지 않는다.
 */
public class BookingException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public BookingException(String message) {
		super(message);
	}

	public BookingException(String message, Throwable cause) {
		super(message, cause);
	}
}
