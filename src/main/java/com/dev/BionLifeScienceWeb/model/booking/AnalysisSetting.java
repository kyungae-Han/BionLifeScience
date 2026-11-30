package com.dev.BionLifeScienceWeb.model.booking;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

import com.dev.BionLifeScienceWeb.config.BookingClockConfig;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import org.springframework.format.annotation.DateTimeFormat;

import lombok.Getter;
import lombok.Setter;

/**
 * 장비측정 예약의 단가·일정·문구 설정. 한 행만 쓴다.
 *
 * 기획 보고서 §8 "요금 설정" 과 §4 "단가는 관리자 설정값으로 둡니다" 를 따른다.
 * 단가·시각·기간·할증률을 코드에 박지 않고 전부 여기서 읽는다.
 *
 * PK 를 1 로 고정해 DB 가 한 행임을 보장한다.
 */
@Entity
@Table(name = "analysis_setting")
@Getter
@Setter
public class AnalysisSetting {

	/** 설정 한 행의 고정 아이디 */
	public static final long ONLY_ID = 1L;

	@Id
	@Column(name = "setting_id")
	private Long settingId = ONLY_ID;

	/* ── 단가 (원) ───────────────────────────────────────────────── */

	@Column(name = "ship_sample_price", nullable = false)
	private Long shipSamplePrice = 600_000L;

	@Column(name = "ship_extra_point_price", nullable = false)
	private Long shipExtraPointPrice = 250_000L;

	@Column(name = "visit_4h_price", nullable = false)
	private Long visit4hPrice = 1_500_000L;

	@Column(name = "visit_8h_price", nullable = false)
	private Long visit8hPrice = 2_500_000L;

	/** 방문 직접 촬영 배율. 0.700 = 30% 할인 (보고서 §2) */
	@Column(name = "visit_self_rate", nullable = false, precision = 4, scale = 3)
	private BigDecimal visitSelfRate = new BigDecimal("0.700");

	@Column(name = "report_price", nullable = false)
	private Long reportPrice = 200_000L;

	@Column(name = "vat_percent", nullable = false)
	private Integer vatPercent = 10;

	/**
	 * 긴급 대응 할증 %. **금액 계산에 넣지 않는다.**
	 * 화면에 안내 문구로만 쓴다 (사용자 결정 2026-11-26).
	 */
	@Column(name = "urgent_percent", nullable = false)
	private Integer urgentPercent = 40;

	/* ── 일정 ────────────────────────────────────────────────────── */

	// 관리자 화면의 <input type="time"> 이 보내는 09:00 을 그대로 읽게 한다.
	// 적지 않으면 로케일에 따라 해석 방식이 달라져 저장이 400 으로 떨어질 수 있다
	@DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
	@Column(name = "morning_start", nullable = false)
	private LocalTime morningStart = LocalTime.of(9, 0);

	// 관리자 화면의 <input type="time"> 이 보내는 09:00 을 그대로 읽게 한다.
	// 적지 않으면 로케일에 따라 해석 방식이 달라져 저장이 400 으로 떨어질 수 있다
	@DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
	@Column(name = "morning_end", nullable = false)
	private LocalTime morningEnd = LocalTime.of(13, 0);

	// 관리자 화면의 <input type="time"> 이 보내는 09:00 을 그대로 읽게 한다.
	// 적지 않으면 로케일에 따라 해석 방식이 달라져 저장이 400 으로 떨어질 수 있다
	@DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
	@Column(name = "afternoon_start", nullable = false)
	private LocalTime afternoonStart = LocalTime.of(14, 0);

	// 관리자 화면의 <input type="time"> 이 보내는 09:00 을 그대로 읽게 한다.
	// 적지 않으면 로케일에 따라 해석 방식이 달라져 저장이 400 으로 떨어질 수 있다
	@DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
	@Column(name = "afternoon_end", nullable = false)
	private LocalTime afternoonEnd = LocalTime.of(18, 0);

	/** 반일 한 칸에 동시에 받을 수 있는 건수. 장비가 한 대라 1이다 */
	@Column(name = "slot_capacity", nullable = false)
	private Integer slotCapacity = 1;

	/** 오늘부터 영업일 며칠 뒤부터 신청할 수 있는지 */
	@Column(name = "lead_business_days", nullable = false)
	private Integer leadBusinessDays = 3;

	/** 오늘부터 며칠 이내까지 신청할 수 있는지 */
	@Column(name = "max_ahead_days", nullable = false)
	private Integer maxAheadDays = 60;

	/**
	 * 휴무·예약 불가일. 한 줄이 하루다.
	 *
	 *   2026-12-25|FULL_DAY|성탄절
	 *   2026-12-31|MORNING|오전 장비 점검
	 *
	 * 설정과 함께 캐시되므로 달력을 그릴 때 휴무일 조회가 따로 나가지 않는다.
	 */
	@Column(name = "holidays", columnDefinition = "TEXT")
	private String holidays;

	/* ── 이메일 인증 (값만 여기 있고, 번호·토큰·횟수는 메모리에서 센다) ──── */

	@Column(name = "verify_ttl_seconds", nullable = false)
	private Integer verifyTtlSeconds = 300;

	@Column(name = "verify_resend_seconds", nullable = false)
	private Integer verifyResendSeconds = 60;

	@Column(name = "verify_max_attempts", nullable = false)
	private Integer verifyMaxAttempts = 5;

	@Column(name = "verify_max_per_email_hour", nullable = false)
	private Integer verifyMaxPerEmailHour = 5;

	@Column(name = "verify_max_per_ip_hour", nullable = false)
	private Integer verifyMaxPerIpHour = 20;

	@Column(name = "verify_token_ttl_seconds", nullable = false)
	private Integer verifyTokenTtlSeconds = 1800;

	/* ── 안내 문구 ───────────────────────────────────────────────── */

	@Column(name = "guide_vat_ko", columnDefinition = "TEXT")
	private String guideVatKo;

	@Column(name = "guide_vat_en", columnDefinition = "TEXT")
	private String guideVatEn;

	/** {0} 자리에 urgentPercent 가 들어간다 */
	@Column(name = "guide_urgent_ko", columnDefinition = "TEXT")
	private String guideUrgentKo;

	@Column(name = "guide_urgent_en", columnDefinition = "TEXT")
	private String guideUrgentEn;

	@Column(name = "guide_jig_ko", columnDefinition = "TEXT")
	private String guideJigKo;

	@Column(name = "guide_jig_en", columnDefinition = "TEXT")
	private String guideJigEn;

	@Column(name = "guide_free_first_ko", columnDefinition = "TEXT")
	private String guideFreeFirstKo;

	@Column(name = "guide_free_first_en", columnDefinition = "TEXT")
	private String guideFreeFirstEn;

	@Column(name = "guide_deduct_ko", columnDefinition = "TEXT")
	private String guideDeductKo;

	@Column(name = "guide_deduct_en", columnDefinition = "TEXT")
	private String guideDeductEn;

	/* ── 알림 ────────────────────────────────────────────────────── */

	/** 신규 신청·변경·취소를 함께 받을 담당 부서 메일 (보고서 §6) */
	@Column(name = "notify_dept_email", length = 255)
	private String notifyDeptEmail;

	/** 하이웍스 메신저 알림을 받을 사용자 아이디 목록. 쉼표로 구분한다 */
	@Column(name = "hiworks_notify_ids", length = 500)
	private String hiworksNotifyIds;

	/**
	 * iCal 구독 주소의 토큰. 관리자 화면에서 만들고 다시 만든다.
	 * 비어 있으면 피드가 404 로 닫힌다.
	 */
	@Column(name = "ical_token", length = 64)
	private String icalToken;

	/* ── 운영 ────────────────────────────────────────────────────── */

	@Column(name = "booking_enabled_yn", nullable = false, length = 1)
	private String bookingEnabledYn = "Y";

	/** 예약 정보 보관 기간(년). 개인정보처리방침에 적은 값과 같아야 한다 */
	@Column(name = "retention_years", nullable = false)
	private Integer retentionYears = 5;

	@Column(name = "updated_at")
	private LocalDateTime updatedAt;

	@Column(name = "updated_by", length = 100)
	private String updatedBy;

	@PreUpdate
	protected void onUpdate() {
		this.updatedAt = LocalDateTime.now(BookingClockConfig.SEOUL);
	}

	/* ── 화면에서 바로 쓰는 파생 값. 저장하지 않는다 ────────────────── */

	@Transient
	public boolean isBookingEnabled() {
		return !"N".equals(bookingEnabledYn);
	}

	@Transient
	public LocalTime slotStart(SlotKind kind) {
		return kind == SlotKind.AFTERNOON ? afternoonStart : morningStart;
	}

	@Transient
	public LocalTime slotEnd(SlotKind kind) {
		return kind == SlotKind.MORNING ? morningEnd : afternoonEnd;
	}
}
