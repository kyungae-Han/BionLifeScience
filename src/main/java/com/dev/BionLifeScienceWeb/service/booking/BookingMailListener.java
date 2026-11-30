package com.dev.BionLifeScienceWeb.service.booking;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.dev.BionLifeScienceWeb.model.booking.BookingStatus;
import com.dev.BionLifeScienceWeb.service.EmailSendService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 상태별 안내 메일. 기획 보고서 §6 "상태별 메일".
 *
 * | 시점 | 받는 사람 |
 * | 신청 접수 | 신청자, 담당 부서 |
 * | 견적·일정 안내 | 신청자 |
 * | 확정 | 신청자 |
 * | 반려 | 신청자 |
 * | 변경·취소 | 신청자, 담당 부서 |
 *
 * **커밋된 뒤에만** 받는다. 저장이 롤백되면 메일은 한 통도 나가지 않는다 (보고서 §6·§8).
 * 반대로 발송이 실패해도 예약은 남는다 — 잡아서 기록만 하고 다시 던지지 않는다.
 *
 * 예약을 **다시 읽지 않는다.** 필요한 값은 이벤트가 싣고 온다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BookingMailListener {

	/** 회사 공용 메일. 설정에 담당 부서 주소가 없을 때의 받는 곳이자 모든 예약 메일의 Reply-To */
	@Value("${app.company-mail:info@bionlifescience.com}")
	private String companyMail;

	private final BookingSettingService settingService;
	private final EmailSendService emailSendService;
	private final HiworksNotifyService hiworksNotifyService;

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void on(BookingStatusChangedEvent event) {
		try {
			sendMail(event);
		} catch (RuntimeException e) {
			// 발송 실패는 예약 실패와 분리해 기록한다 (보고서 §8).
			// 개인정보는 로그에 남기지 않는다 — 예약번호만 적는다
			log.error("예약 안내 메일을 보내지 못했다. bookingNo={} to={}",
					event.bookingNo(), event.to(), e);
		}

		try {
			hiworksNotifyService.onStatusChanged(event);
		} catch (RuntimeException e) {
			log.error("하이웍스 알림을 보내지 못했다. bookingNo={}", event.bookingNo(), e);
		}
	}

	private void sendMail(BookingStatusChangedEvent event) {
		Mail mail = compose(event);
		if (mail == null) {
			return;
		}

		List<String> to = new ArrayList<>();
		to.add(event.email());
		if (mail.alsoDept()) {
			// 설정이 비어 있어도 접수·변경·취소는 반드시 회사 메일함에 남아야 한다.
			// 관리자가 실수로 칸을 비우면 아무도 모르게 신청이 들어오는 일이 생긴다
			String dept = settingService.get().getNotifyDeptEmail();
			to.add(dept != null && !dept.isBlank() ? dept : companyMail);
		}

		emailSendService.send(to.toArray(new String[0]), mail.subject(), mail.body(), companyMail);
	}

	private Mail compose(BookingStatusChangedEvent event) {
		String no = event.bookingNo();

		if (event.rescheduled()) {
			return new Mail("[바이온라이프사이언스] 장비측정 예약 일정이 변경되었습니다 (" + no + ")",
					body(event, "예약 일정이 변경되었습니다.", event.reason()), true);
		}

		BookingStatus to = event.to();
		if (to == null) {
			return null;
		}

		return switch (to) {
			case RECEIVED -> new Mail("[바이온라이프사이언스] 장비측정 예약 신청이 접수되었습니다 (" + no + ")",
					body(event, "신청이 접수되었습니다. 담당자가 확인한 뒤 가능한 일정과 금액을 안내드립니다.", null), true);

			case QUOTED -> new Mail("[바이온라이프사이언스] 장비측정 예약 견적·일정 안내 (" + no + ")",
					body(event, "담당자가 정한 일정과 예상 금액을 안내드립니다.", event.reason()), false);

			case CONFIRMED -> new Mail("[바이온라이프사이언스] 장비측정 예약이 확정되었습니다 (" + no + ")",
					body(event, "예약이 확정되었습니다. 아래 일정으로 준비해 주세요.", null), false);

			case REJECTED -> new Mail("[바이온라이프사이언스] 장비측정 예약 신청 결과 안내 (" + no + ")",
					body(event, "신청을 진행하기 어려워 안내드립니다.", event.reason()), false);

			case CANCELLED -> new Mail("[바이온라이프사이언스] 장비측정 예약이 취소되었습니다 (" + no + ")",
					body(event, "예약이 취소되었습니다.", event.reason()), true);

			// 검토 중·시료 수령·측정 완료·결과 회신은 메일을 보내지 않는다.
			// 보고서 §6 의 표에 없다. 메일이 잦으면 사람들이 읽지 않게 된다
			default -> null;
		};
	}

	private String body(BookingStatusChangedEvent event, String lead, String reason) {
		StringBuilder sb = new StringBuilder();
		sb.append("<div style=\"font-family:'Malgun Gothic',sans-serif;font-size:14px;color:#222;line-height:1.7\">");
		sb.append("<p>").append(escape(event.applicantName())).append("님, ").append(lead).append("</p>");

		sb.append("<table style=\"border-collapse:collapse;margin:16px 0\">");
		row(sb, "예약번호", event.bookingNo());
		row(sb, "신청 유형", event.bookingType() == null ? null : event.bookingType().getKoLabel());
		row(sb, "회사명", event.companyName());
		if (event.shipDate() != null) {
			row(sb, "발송 예정일", String.valueOf(event.shipDate()));
		}
		if (event.hasSchedule()) {
			String slot = event.confirmedSlot() == null ? "" : " " + event.confirmedSlot().getKoLabel();
			row(sb, "확정 일정", event.confirmedDate() + slot);
		}
		row(sb, "예상 금액", String.format("%,d원 (VAT 별도)", event.quoteSubtotal()));
		row(sb, "진행 상태", event.to() == null ? "" : event.to().getKoLabel());
		sb.append("</table>");

		if (reason != null && !reason.isBlank()) {
			sb.append("<p><strong>안내</strong><br>").append(escape(reason)).append("</p>");
		}

		if (event.urgent() && event.urgentGuide() != null) {
			sb.append("<p style=\"color:#555\">").append(escape(event.urgentGuide())).append("</p>");
		}

		sb.append("<p style=\"color:#888;font-size:12px\">본 메일은 신청하신 내용에 따라 자동으로 발송되었습니다. ")
				.append("문의는 이 메일로 회신해 주세요.</p>");
		sb.append("</div>");
		return sb.toString();
	}

	private void row(StringBuilder sb, String label, String value) {
		sb.append("<tr>")
				.append("<th style=\"text-align:left;padding:4px 16px 4px 0;color:#666;font-weight:500\">")
				.append(label).append("</th>")
				.append("<td style=\"padding:4px 0\">").append(escape(value)).append("</td>")
				.append("</tr>");
	}

	/** 메일 본문은 HTML 로 나간다. 고객이 적은 값이 태그로 해석되지 않게 막는다 */
	private String escape(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("&", "&amp;")
				.replace("<", "&lt;")
				.replace(">", "&gt;")
				.replace("\"", "&quot;")
				.replace("\n", "<br>");
	}

	/** alsoDept 가 true 면 담당 부서에도 같이 보낸다 (보고서 §6 표) */
	private record Mail(String subject, String body, boolean alsoDept) {
	}
}
