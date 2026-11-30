package com.dev.BionLifeScienceWeb.service.booking;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.springframework.stereotype.Service;

import com.dev.BionLifeScienceWeb.config.BookingClockConfig;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisBooking;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.BookingStatus;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisBookingRepository;

import lombok.RequiredArgsConstructor;

/**
 * 확정 일정을 iCalendar 로 만든다. 구독자가 하이웍스
 * [내 캘린더 ＋ → 외부 캘린더 구독하기] 에 주소를 한 번 붙여 넣으면 자동으로 따라온다.
 *
 * 라이브러리를 넣지 않고 문자열로 만든다 (보고서 §8: 새 라이브러리 최소화).
 * 지켜야 하는 것:
 * - 줄 끝은 CRLF, 한 줄은 75옥텟을 넘지 않게 접는다 (RFC 5545)
 * - 시각은 UTC(Z)로 적는다. 한국은 서머타임이 없어 변환이 정확하고,
 *   VTIMEZONE 블록을 쓰지 않아도 어떤 달력에서나 같게 보인다
 * - **UID 는 예약 아이디로 고정한다.** 일정을 바꿀 때 UID 가 달라지면
 *   구독자 달력에 옛 일정이 남아 두 개로 보인다
 * - SEQUENCE 를 올려야 구독자 달력이 바뀐 일정을 받아들인다
 * - 제목·본문에 **개인정보를 넣지 않는다.** 주소를 아는 사람은 누구나 열 수 있다
 */
@Service
@RequiredArgsConstructor
public class BookingIcalService {

	private static final String CRLF = "\r\n";
	private static final DateTimeFormatter UTC_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
	private static final DateTimeFormatter DATE_ONLY = DateTimeFormatter.ofPattern("yyyyMMdd");

	/** SEQUENCE 를 32비트 안에 두기 위한 기준 시각 */
	private static final LocalDateTime SEQ_EPOCH = LocalDateTime.of(2026, 1, 1, 0, 0);

	private final AnalysisBookingRepository bookingRepository;
	private final BookingSettingService settingService;
	private final Clock clock;

	public String render() {
		LocalDate today = LocalDate.now(clock);
		List<AnalysisBooking> bookings = bookingRepository
				.findByStatusInAndConfirmedDateBetweenOrderByConfirmedDateAscConfirmedSlotAsc(
						List.of(BookingStatus.CONFIRMED, BookingStatus.SAMPLE_RECEIVED, BookingStatus.MEASURED),
						today.minusDays(90), today.plusDays(365));

		AnalysisSetting setting = settingService.get();
		String stamp = ZonedDateTime.now(clock).withZoneSameInstant(ZoneOffset.UTC).format(UTC_STAMP);

		StringBuilder sb = new StringBuilder();
		line(sb, "BEGIN:VCALENDAR");
		line(sb, "VERSION:2.0");
		line(sb, "PRODID:-//Bion Lifescience//Analysis Booking//KO");
		line(sb, "CALSCALE:GREGORIAN");
		line(sb, "METHOD:PUBLISH");
		line(sb, "X-WR-CALNAME:바이온 장비측정 예약");
		line(sb, "X-WR-TIMEZONE:Asia/Seoul");

		for (AnalysisBooking booking : bookings) {
			if (booking.getConfirmedDate() == null) {
				continue;
			}
			writeEvent(sb, booking, setting, stamp);
		}

		line(sb, "END:VCALENDAR");
		return sb.toString();
	}

	private void writeEvent(StringBuilder sb, AnalysisBooking booking, AnalysisSetting setting, String stamp) {
		LocalDate date = booking.getConfirmedDate();
		SlotKind slot = booking.getConfirmedSlot();

		line(sb, "BEGIN:VEVENT");
		line(sb, "UID:booking-" + booking.getBookingId() + "@bionlifescience.com");
		line(sb, "DTSTAMP:" + stamp);
		line(sb, "SEQUENCE:" + sequence(booking));

		if (slot == null) {
			// 발송 측정은 방문 시각이 없다. 하루 종일 일정으로 둔다.
			// DTEND 는 끝나는 다음 날이다 (RFC 5545 의 날짜 전용 일정 규칙)
			line(sb, "DTSTART;VALUE=DATE:" + date.format(DATE_ONLY));
			line(sb, "DTEND;VALUE=DATE:" + date.plusDays(1).format(DATE_ONLY));
		} else {
			line(sb, "DTSTART:" + utc(date, setting.slotStart(slot == SlotKind.FULL_DAY ? SlotKind.MORNING : slot)));
			line(sb, "DTEND:" + utc(date, setting.slotEnd(slot == SlotKind.FULL_DAY ? SlotKind.AFTERNOON : slot)));
		}

		line(sb, "SUMMARY:" + escape(summary(booking)));
		line(sb, "DESCRIPTION:" + escape("예약번호 " + booking.getBookingNo()));
		line(sb, "STATUS:CONFIRMED");
		line(sb, "TRANSP:OPAQUE");
		line(sb, "END:VEVENT");
	}

	/**
	 * 제목. 업체명·사람 이름·연락처를 넣지 않는다.
	 * 누가 신청했는지는 관리자 화면에서 예약번호로 찾는다.
	 */
	private String summary(AnalysisBooking booking) {
		StringBuilder sb = new StringBuilder();
		sb.append(booking.getBookingType().getKoLabel());
		if (booking.getConfirmedSlot() != null) {
			sb.append(" · ").append(booking.getConfirmedSlot().getKoLabel());
		}
		sb.append(" · ").append(booking.getStatus().getKoLabel());
		return sb.toString();
	}

	/**
	 * 바뀔 때마다 커지는 번호. 마지막 수정 시각을 분 단위로 센다.
	 * 2026년 1월 1일을 0으로 잡아 32비트를 넘지 않는다.
	 */
	private long sequence(AnalysisBooking booking) {
		LocalDateTime at = booking.getUpdatedAt() != null ? booking.getUpdatedAt() : booking.getCreatedAt();
		if (at == null) {
			return 0L;
		}
		long minutes = java.time.Duration.between(SEQ_EPOCH, at).toMinutes();
		return Math.max(0L, minutes);
	}

	private String utc(LocalDate date, java.time.LocalTime time) {
		return date.atTime(time)
				.atZone(BookingClockConfig.SEOUL)
				.withZoneSameInstant(ZoneOffset.UTC)
				.format(UTC_STAMP);
	}

	/** iCalendar 의 TEXT 값에서 특별한 뜻을 가지는 글자를 막는다 */
	private String escape(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("\\", "\\\\")
				.replace(";", "\\;")
				.replace(",", "\\,")
				.replace("\r\n", "\\n")
				.replace("\n", "\\n");
	}

	/**
	 * 한 줄을 넣는다. 75옥텟을 넘으면 접는다.
	 * 접는 줄은 앞에 공백 한 칸을 둔다. UTF-8 글자 중간에서 자르면 깨지므로 바이트로 센다.
	 */
	private void line(StringBuilder sb, String content) {
		byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
		if (bytes.length <= 75) {
			sb.append(content).append(CRLF);
			return;
		}

		int start = 0;
		boolean first = true;
		while (start < bytes.length) {
			int limit = first ? 75 : 74;
			int end = Math.min(start + limit, bytes.length);
			// 글자 중간(continuation byte)에서 끊기지 않게 뒤로 물린다
			while (end > start && end < bytes.length && (bytes[end] & 0xC0) == 0x80) {
				end--;
			}
			String piece = new String(bytes, start, end - start, StandardCharsets.UTF_8);
			sb.append(first ? "" : " ").append(piece).append(CRLF);
			start = end;
			first = false;
		}
	}
}
