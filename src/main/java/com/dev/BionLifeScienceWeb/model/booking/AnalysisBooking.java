package com.dev.BionLifeScienceWeb.model.booking;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.dev.BionLifeScienceWeb.config.BookingClockConfig;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;

/**
 * 장비측정 예약 한 건. 기획 보고서 §4·§8.
 *
 * 접수 시점에는 희망 일정만 들고 있고, 담당자가 승인하면 confirmedDate/confirmedSlot 이 채워지며
 * 그때 비로소 캘린더 칸을 점유한다 (보고서 §5).
 *
 * 금액은 제출 때 서버가 다시 계산한 값을 넣는다. 화면에서 온 금액은 쓰지 않는다.
 *
 * **예약번호는 컬럼이 아니다.** 아이디와 접수일로 만들어 쓴다.
 * 컬럼으로 두면 INSERT 때 임시값을 넣었다가 아이디가 정해진 뒤 UPDATE 로 덮어야 한다.
 * 임시값은 DB 를 타지 않는다.
 *
 * Lombok 의 @Data·@ToString 을 쓰지 않는다. toString 이 연관을 따라가며
 * StackOverflowError 가 난다 (CLAUDE.md §13).
 */
@Entity
@Table(name = "analysis_booking")
@Getter
@Setter
public class AnalysisBooking {

	private static final DateTimeFormatter NO_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "booking_id")
	private Long bookingId;

	@Enumerated(EnumType.STRING)
	@Column(name = "booking_type", nullable = false, length = 20)
	private BookingType bookingType;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private BookingStatus status = BookingStatus.RECEIVED;

	/* ── 측정 조건 (보고서 §4 2단계) ────────────────────────────────── */

	@Column(name = "sample_count", nullable = false)
	private int sampleCount;

	@Column(name = "extra_point_sets", nullable = false)
	private int extraPointSets;

	@Column(name = "visit_4h_count", nullable = false)
	private int visit4hCount;

	@Column(name = "visit_8h_count", nullable = false)
	private int visit8hCount;

	@Column(name = "report_count", nullable = false)
	private int reportCount;

	/** 긴급 대응 희망. 금액에는 넣지 않고 담당자가 따로 안내한다 */
	@Column(name = "urgent_yn", nullable = false, length = 1)
	private String urgentYn = "N";

	/** 발송 측정의 발송 예정일 */
	@Column(name = "ship_date")
	private LocalDate shipDate;

	@Column(name = "sample_note", columnDefinition = "TEXT")
	private String sampleNote;

	/* ── 희망 일정 (보고서 §4 3단계) ────────────────────────────────── */

	@Column(name = "wish_date")
	private LocalDate wishDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "wish_slot", length = 20)
	private SlotKind wishSlot;

	/* ── 신청자 (보고서 §4 4단계). 최소 항목만 받는다 ─────────────────── */

	@Column(name = "company_name", nullable = false, length = 200)
	private String companyName;

	@Column(name = "applicant_name", nullable = false, length = 100)
	private String applicantName;

	@Column(name = "phone", nullable = false, length = 40)
	private String phone;

	@Column(name = "email", nullable = false, length = 255)
	private String email;

	@Column(name = "privacy_agree_yn", nullable = false, length = 1)
	private String privacyAgreeYn = "N";

	/* ── 서버가 다시 계산한 예상 금액 ───────────────────────────────── */

	@Column(name = "quote_subtotal", nullable = false)
	private long quoteSubtotal;

	@Column(name = "quote_vat", nullable = false)
	private long quoteVat;

	@Column(name = "quote_total", nullable = false)
	private long quoteTotal;

	/* ── 확정 일정. 승인 전에는 비어 있다 ──────────────────────────── */

	@Column(name = "confirmed_date")
	private LocalDate confirmedDate;

	@Enumerated(EnumType.STRING)
	@Column(name = "confirmed_slot", length = 20)
	private SlotKind confirmedSlot;

	@Column(name = "admin_memo", columnDefinition = "TEXT")
	private String adminMemo;

	@Column(name = "reject_reason", length = 500)
	private String rejectReason;

	@Column(name = "cancel_reason", length = 500)
	private String cancelReason;

	/** 같은 요청이 두 번 와도 한 건만 들어가게 한다 (보고서 §8) */
	@Column(name = "idempotency_key", length = 64)
	private String idempotencyKey;

	@Column(name = "client_ip", length = 45)
	private String clientIp;

	@Column(name = "created_at", updatable = false)
	private LocalDateTime createdAt;

	@Column(name = "updated_at")
	private LocalDateTime updatedAt;

	@PrePersist
	protected void onCreate() {
		LocalDateTime now = LocalDateTime.now(BookingClockConfig.SEOUL);
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	protected void onUpdate() {
		this.updatedAt = LocalDateTime.now(BookingClockConfig.SEOUL);
	}

	/* ── 화면에서 바로 쓰는 파생 값. 저장하지 않는다 ────────────────── */

	/**
	 * 고객에게 알려 주는 예약번호. BK20261130-0081
	 *
	 * 저장하지 않고 아이디와 접수일로 만든다. 아이디가 유일하므로 번호도 유일하다.
	 * 그날 몇 번째인지로 세면 같은 순간에 두 건이 들어올 때 번호가 겹친다.
	 */
	@Transient
	public String getBookingNo() {
		return bookingNoOf(bookingId, createdAt);
	}

	/** 주어진 아이디·접수일로 예약번호를 만든다. 번호로 예약을 찾을 때도 같은 규칙을 쓴다 */
	public static String bookingNoOf(Long id, LocalDateTime createdAt) {
		if (id == null) {
			return null;
		}
		LocalDate day = createdAt == null ? LocalDate.now(BookingClockConfig.SEOUL) : createdAt.toLocalDate();
		return "BK" + day.format(NO_DATE) + "-" + String.format("%04d", id);
	}

	/** BK20261130-0081 에서 아이디만 뽑는다. 꼴이 다르면 null */
	public static Long idFromBookingNo(String bookingNo) {
		if (bookingNo == null) {
			return null;
		}
		String text = bookingNo.trim().toUpperCase();
		if (!text.matches("BK\\d{8}-\\d+")) {
			return null;
		}
		try {
			return Long.parseLong(text.substring(text.indexOf('-') + 1));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	@Transient
	public boolean isUrgent() {
		return "Y".equals(urgentYn);
	}

	@Transient
	public boolean isPrivacyAgreed() {
		return "Y".equals(privacyAgreeYn);
	}

	@Transient
	public boolean isConfirmedScheduled() {
		return confirmedDate != null && confirmedSlot != null;
	}
}
