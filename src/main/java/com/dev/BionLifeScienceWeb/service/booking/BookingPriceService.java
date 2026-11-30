package com.dev.BionLifeScienceWeb.service.booking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.dev.BionLifeScienceWeb.dto.booking.PriceBreakdown;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.BookingType;
import com.dev.BionLifeScienceWeb.util.EnText;

import lombok.RequiredArgsConstructor;

/**
 * 예상 금액을 계산한다. 기획 보고서 §4 "예상 금액 계산" 의 공식을 그대로 쓴다.
 *
 * | 유형 | 계산식 |
 * | 발송 | (시료 수 × 시료단가) + (추가 묶음 × 묶음단가) + (리포트 수 × 리포트단가) |
 * | 방문 | (4시간 × 4시간단가 + 8시간 × 8시간단가) + (리포트 수 × 리포트단가) |
 * | 방문 직접 촬영 | 방문 측정비에 배율(기본 0.7)을 곱한 뒤 리포트 비용을 더한다 |
 *
 * 단가는 전부 설정에서 읽는다. 코드에 박지 않는다.
 *
 * **긴급 대응 +40% 는 계산에 넣지 않는다.** 화면에 문구로만 안내하고
 * 실제 금액은 담당자가 견적으로 알린다 (사용자 결정 2026-11-26).
 * 레퍼런스 자체가 계산기(리포트 포함)와 요금표(기본 요금에만 가산)로 서로 달라
 * 어느 쪽이 맞는지 확정되지 않았기 때문이다 (보고서 §2 마지막 줄).
 *
 * 금액은 모두 long(원)이다. 배율만 BigDecimal 로 곱하고 바로 반올림한다.
 * double 로 곱하면 1,750,000 이 1,749,999.99… 로 떨어질 수 있다.
 */
@Service
@RequiredArgsConstructor
public class BookingPriceService {

	/** 한 신청에서 받을 수 있는 수량 상한. 터무니없는 값으로 금액이 넘치지 않게 한다 */
	private static final int MAX_COUNT = 99;

	private final BookingSettingService settingService;
	private final EnText enText;

	public PriceBreakdown quote(BookingType type, int sampleCount, int extraPointSets,
			int visit4h, int visit8h, int reportCount) {

		AnalysisSetting s = settingService.get();
		List<PriceBreakdown.Line> lines = new ArrayList<>();

		int samples = clamp(sampleCount);
		int extras = clamp(extraPointSets);
		int v4 = clamp(visit4h);
		int v8 = clamp(visit8h);
		int reports = clamp(reportCount);

		long subtotal = 0L;

		if (type == BookingType.SHIP) {
			if (samples > 0) {
				long amount = s.getShipSamplePrice() * samples;
				lines.add(line(pick("발송 측정 시료", "Sample measurement"), samples, amount));
				subtotal += amount;
			}
			if (extras > 0) {
				long amount = s.getShipExtraPointPrice() * extras;
				lines.add(line(pick("추가 10지점 묶음", "Extra 10-point set"), extras, amount));
				subtotal += amount;
			}

		} else if (type == BookingType.VISIT || type == BookingType.VISIT_SELF) {
			long visitBase = 0L;
			if (v4 > 0) {
				visitBase += s.getVisit4hPrice() * v4;
			}
			if (v8 > 0) {
				visitBase += s.getVisit8hPrice() * v8;
			}

			if (type == BookingType.VISIT_SELF) {
				long discounted = applyRate(visitBase, s.getVisitSelfRate());
				if (v4 > 0 || v8 > 0) {
					lines.add(line(pick("방문 직접 촬영", "On-site self imaging"), v4 + v8, discounted));
				}
				subtotal += discounted;
			} else {
				if (v4 > 0) {
					long amount = s.getVisit4hPrice() * v4;
					lines.add(line(pick("방문 측정 4시간", "On-site 4 hours"), v4, amount));
					subtotal += amount;
				}
				if (v8 > 0) {
					long amount = s.getVisit8hPrice() * v8;
					lines.add(line(pick("방문 측정 8시간", "On-site 8 hours"), v8, amount));
					subtotal += amount;
				}
			}
		}

		if (reports > 0) {
			long amount = s.getReportPrice() * reports;
			lines.add(line(pick("분석 리포트", "Analysis report"), reports, amount));
			subtotal += amount;
		}

		long vat = applyPercent(subtotal, s.getVatPercent());
		return new PriceBreakdown(List.copyOf(lines), subtotal, vat, subtotal + vat);
	}

	/** 배율을 곱해 원 단위로 반올림한다 */
	private long applyRate(long amount, BigDecimal rate) {
		if (rate == null) {
			return amount;
		}
		return BigDecimal.valueOf(amount).multiply(rate).setScale(0, RoundingMode.HALF_UP).longValue();
	}

	private long applyPercent(long amount, Integer percent) {
		if (percent == null || percent <= 0) {
			return 0L;
		}
		return BigDecimal.valueOf(amount)
				.multiply(BigDecimal.valueOf(percent))
				.divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
				.longValue();
	}

	private PriceBreakdown.Line line(String label, int count, long amount) {
		return new PriceBreakdown.Line(label + " × " + count, amount);
	}

	private String pick(String ko, String en) {
		return enText.isEnglish() ? en : ko;
	}

	private int clamp(int value) {
		if (value < 0) {
			return 0;
		}
		return Math.min(value, MAX_COUNT);
	}
}
