package com.dev.BionLifeScienceWeb.service.booking;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.dev.BionLifeScienceWeb.dto.booking.Holiday;
import com.dev.BionLifeScienceWeb.model.booking.AnalysisSetting;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;
import com.dev.BionLifeScienceWeb.repository.booking.AnalysisSettingRepository;
import com.dev.BionLifeScienceWeb.util.EnText;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 장비측정 예약의 단가·일정·문구 설정을 꺼내 준다.
 *
 * 신청 화면 한 장에서 설정을 여러 번 읽는다 (단가, 안내 문구, 신청 가능 기간).
 * 그래서 한 번 읽어 들고 있고, 관리자에서 저장하면 비운다. PageTextService 와 같은 방식이다.
 *
 * 화면에서 이렇게 쓴다.
 *   th:text="${@bookingSetting.get().visit4hPrice}"
 *   th:text="${@bookingSetting.urgentGuide()}"
 */
@Slf4j
@Service("bookingSetting")
@RequiredArgsConstructor
public class BookingSettingService {

	private final AnalysisSettingRepository settingRepository;
	private final EnText enText;

	/** 한 행뿐이라 Map 이 아니라 참조 하나면 된다 */
	private final AtomicReference<AnalysisSetting> cache = new AtomicReference<>();

	/**
	 * 설정 한 행. 없으면 기본값 한 행을 만들어 돌려준다.
	 *
	 * 읽기에 트랜잭션을 걸지 않는다. 테이블이 아직 없는 DB 에서 조회가 깨지면
	 * 트랜잭션이 롤백 표시를 받아 화면 전체가 죽기 때문이다 (PageTextService 와 같은 이유).
	 */
	public AnalysisSetting get() {
		AnalysisSetting cached = cache.get();
		if (cached != null) {
			return cached;
		}

		AnalysisSetting loaded;
		try {
			loaded = settingRepository.findById(AnalysisSetting.ONLY_ID)
					.orElseGet(() -> settingRepository.save(new AnalysisSetting()));
		} catch (RuntimeException e) {
			// analysis_setting 이 아직 없는 DB 일 수 있다 (SQL 을 돌리기 전에 배포한 경우).
			// 기본값을 돌려주고 들고 있지 않는다. 그래야 SQL 을 돌린 뒤
			// 톰캣을 다시 띄우지 않아도 따라온다
			log.warn("analysis_setting 을 읽지 못했다. 기본값으로 화면을 그린다", e);
			return new AnalysisSetting();
		}

		cache.set(loaded);
		return loaded;
	}

	/**
	 * 관리자 화면에서 넘어온 값으로 덮어쓴다.
	 * 받은 객체를 그대로 저장하지 않고 필드를 옮겨 담는다 — 화면에 없는 칸이 null 로 덮이지 않게.
	 */
	@Transactional
	public void save(AnalysisSetting form, String adminId) {
		AnalysisSetting row = settingRepository.findById(AnalysisSetting.ONLY_ID)
				.orElseGet(AnalysisSetting::new);
		row.setSettingId(AnalysisSetting.ONLY_ID);

		copyIfPresent(form, row);
		row.setUpdatedBy(fit(adminId, 100));
		settingRepository.save(row);

		clearCacheAfterCommit();
	}

	/** 칸보다 긴 값이 들어와도 저장이 깨지지 않게 자른다 */
	private String fit(String value, int max) {
		if (value == null) {
			return null;
		}
		return value.length() <= max ? value : value.substring(0, max);
	}

	private void copyIfPresent(AnalysisSetting from, AnalysisSetting to) {
		if (from.getShipSamplePrice() != null)      to.setShipSamplePrice(from.getShipSamplePrice());
		if (from.getShipExtraPointPrice() != null)  to.setShipExtraPointPrice(from.getShipExtraPointPrice());
		if (from.getVisit4hPrice() != null)         to.setVisit4hPrice(from.getVisit4hPrice());
		if (from.getVisit8hPrice() != null)         to.setVisit8hPrice(from.getVisit8hPrice());
		if (from.getVisitSelfRate() != null)        to.setVisitSelfRate(from.getVisitSelfRate());
		if (from.getReportPrice() != null)          to.setReportPrice(from.getReportPrice());
		if (from.getVatPercent() != null)           to.setVatPercent(from.getVatPercent());
		if (from.getUrgentPercent() != null)        to.setUrgentPercent(from.getUrgentPercent());

		if (from.getMorningStart() != null)         to.setMorningStart(from.getMorningStart());
		if (from.getMorningEnd() != null)           to.setMorningEnd(from.getMorningEnd());
		if (from.getAfternoonStart() != null)       to.setAfternoonStart(from.getAfternoonStart());
		if (from.getAfternoonEnd() != null)         to.setAfternoonEnd(from.getAfternoonEnd());
		if (from.getSlotCapacity() != null)         to.setSlotCapacity(from.getSlotCapacity());
		if (from.getLeadBusinessDays() != null)     to.setLeadBusinessDays(from.getLeadBusinessDays());
		if (from.getMaxAheadDays() != null)         to.setMaxAheadDays(from.getMaxAheadDays());

		if (from.getVerifyTtlSeconds() != null)        to.setVerifyTtlSeconds(from.getVerifyTtlSeconds());
		if (from.getVerifyResendSeconds() != null)     to.setVerifyResendSeconds(from.getVerifyResendSeconds());
		if (from.getVerifyMaxAttempts() != null)       to.setVerifyMaxAttempts(from.getVerifyMaxAttempts());
		if (from.getVerifyMaxPerEmailHour() != null)   to.setVerifyMaxPerEmailHour(from.getVerifyMaxPerEmailHour());
		if (from.getVerifyMaxPerIpHour() != null)      to.setVerifyMaxPerIpHour(from.getVerifyMaxPerIpHour());
		if (from.getVerifyTokenTtlSeconds() != null)   to.setVerifyTokenTtlSeconds(from.getVerifyTokenTtlSeconds());

		// 문구는 비우는 것도 뜻이 있다. 빈 문자열이면 null 로 넣어 화면의 원래 글이 남게 한다
		to.setGuideVatKo(blankToNull(from.getGuideVatKo()));
		to.setGuideVatEn(blankToNull(from.getGuideVatEn()));
		to.setGuideUrgentKo(blankToNull(from.getGuideUrgentKo()));
		to.setGuideUrgentEn(blankToNull(from.getGuideUrgentEn()));
		to.setGuideJigKo(blankToNull(from.getGuideJigKo()));
		to.setGuideJigEn(blankToNull(from.getGuideJigEn()));
		to.setGuideFreeFirstKo(blankToNull(from.getGuideFreeFirstKo()));
		to.setGuideFreeFirstEn(blankToNull(from.getGuideFreeFirstEn()));
		to.setGuideDeductKo(blankToNull(from.getGuideDeductKo()));
		to.setGuideDeductEn(blankToNull(from.getGuideDeductEn()));

		to.setNotifyDeptEmail(blankToNull(from.getNotifyDeptEmail()));
		to.setHiworksNotifyIds(blankToNull(from.getHiworksNotifyIds()));

		if (from.getBookingEnabledYn() != null)     to.setBookingEnabledYn(from.getBookingEnabledYn());
		// 휴무일과 구독 토큰은 이 폼에 칸이 없다. 건드리면 저장할 때마다 지워진다
		if (from.getRetentionYears() != null)       to.setRetentionYears(from.getRetentionYears());
	}

	/* ── 휴무일. 설정 한 칸에 글로 들어 있다 ─────────────────────────── */

	/**
	 * 휴무일 목록. 설정 캐시에서 읽으므로 **쿼리가 나가지 않는다.**
	 * 잘못 적힌 줄은 건너뛴다 — 한 줄 때문에 달력 전체가 깨지지 않게.
	 */
	public List<Holiday> holidays() {
		String raw = get().getHolidays();
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		List<Holiday> list = new ArrayList<>();
		for (String line : raw.split("\\R")) {
			Holiday holiday = Holiday.parse(line);
			if (holiday != null) {
				list.add(holiday);
			}
		}
		list.sort(Comparator.comparing(Holiday::date).thenComparing(h -> h.half().name()));
		return List.copyOf(list);
	}

	/** 오늘 이후만. 관리자 화면에 보여 줄 목록 */
	public List<Holiday> upcomingHolidays(LocalDate from) {
		return holidays().stream().filter(h -> !h.date().isBefore(from)).toList();
	}

	@Transactional
	public void addHoliday(LocalDate date, SlotKind half, String reason) {
		if (date == null) {
			return;
		}
		SlotKind kind = half == null ? SlotKind.FULL_DAY : half;
		List<Holiday> list = new ArrayList<>(holidays());
		// 같은 날·같은 칸이 두 번 들어가지 않게 한다. 테이블의 유니크 제약을 대신한다
		list.removeIf(h -> h.date().equals(date) && h.half() == kind);
		list.add(new Holiday(date, kind, reason));
		writeHolidays(list);
	}

	@Transactional
	public void removeHoliday(LocalDate date, SlotKind half) {
		List<Holiday> list = new ArrayList<>(holidays());
		list.removeIf(h -> h.date().equals(date) && h.half() == half);
		writeHolidays(list);
	}

	private void writeHolidays(List<Holiday> list) {
		list.sort(Comparator.comparing(Holiday::date).thenComparing(h -> h.half().name()));
		String text = list.stream().map(Holiday::toLine).collect(Collectors.joining("\n"));

		AnalysisSetting row = settingRepository.findById(AnalysisSetting.ONLY_ID)
				.orElseGet(AnalysisSetting::new);
		row.setSettingId(AnalysisSetting.ONLY_ID);
		row.setHolidays(text.isEmpty() ? null : text);
		settingRepository.save(row);

		clearCacheAfterCommit();
	}

	/* ── 화면이 바로 쓰는 안내 문구 ─────────────────────────────────── */

	public String vatGuide() {
		return enText.pick(get().getGuideVatKo(), get().getGuideVatEn());
	}

	/** {0} 자리에 할증 %를 넣어 돌려준다. 숫자를 두 군데 적어 어긋나는 것을 막는다 */
	public String urgentGuide() {
		AnalysisSetting s = get();
		String text = enText.pick(s.getGuideUrgentKo(), s.getGuideUrgentEn());
		if (text == null) {
			return null;
		}
		return text.replace("{0}", String.valueOf(s.getUrgentPercent()));
	}

	public String jigGuide() {
		return enText.pick(get().getGuideJigKo(), get().getGuideJigEn());
	}

	public String freeFirstGuide() {
		return enText.pick(get().getGuideFreeFirstKo(), get().getGuideFreeFirstEn());
	}

	public String deductGuide() {
		return enText.pick(get().getGuideDeductKo(), get().getGuideDeductEn());
	}

	/** 방문 직접 촬영 4시간 금액. 요금표가 숫자를 따로 적지 않게 여기서 계산한다 */
	public long selfPrice4h() {
		return applyRate(get().getVisit4hPrice(), get().getVisitSelfRate());
	}

	/** 방문 직접 촬영 8시간 금액 */
	public long selfPrice8h() {
		return applyRate(get().getVisit8hPrice(), get().getVisitSelfRate());
	}

	private long applyRate(Long amount, java.math.BigDecimal rate) {
		if (amount == null) {
			return 0L;
		}
		if (rate == null) {
			return amount;
		}
		return java.math.BigDecimal.valueOf(amount).multiply(rate)
				.setScale(0, java.math.RoundingMode.HALF_UP).longValue();
	}

	/** 할인율을 % 로. 0.7 이면 30 */
	public int selfDiscountPercent() {
		java.math.BigDecimal rate = get().getVisitSelfRate();
		if (rate == null) {
			return 0;
		}
		return java.math.BigDecimal.ONE.subtract(rate)
				.multiply(java.math.BigDecimal.valueOf(100))
				.setScale(0, java.math.RoundingMode.HALF_UP).intValue();
	}

	/** 하이웍스 알림을 받을 아이디 목록. 비면 빈 배열 */
	public String[] hiworksNotifyIdList() {
		String raw = get().getHiworksNotifyIds();
		if (raw == null || raw.isBlank()) {
			return new String[0];
		}
		return raw.split("\\s*,\\s*");
	}

	public void clearCache() {
		cache.set(null);
	}

	/**
	 * 커밋이 끝난 뒤에 버린다.
	 * 커밋 전에 버리면 그 사이에 들어온 요청이 옛 값을 다시 들고 앉는다.
	 */
	private void clearCacheAfterCommit() {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			clearCache();
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				clearCache();
			}
		});
	}

	private String blankToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}
}
