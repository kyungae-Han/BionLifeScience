package com.dev.BionLifeScienceWeb.dto.booking;

import java.util.List;

/**
 * 예상 금액 내역. 기획 보고서 §4.
 *
 * subtotal 은 **VAT 별도** 금액이다. 화면에 그대로 "VAT 별도" 로 적는다.
 * 긴급 대응 할증은 여기에 **들어 있지 않다** — 문구로만 안내한다 (사용자 결정 2026-11-26).
 */
public record PriceBreakdown(List<Line> lines, long subtotal, long vat, long total) {

	public record Line(String label, long amount) {
	}

	public static PriceBreakdown empty() {
		return new PriceBreakdown(List.of(), 0L, 0L, 0L);
	}
}
