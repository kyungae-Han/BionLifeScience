package com.dev.BionLifeScienceWeb.model.booking;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.dev.BionLifeScienceWeb.config.BookingClockConfig;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 확정된 예약이 잡은 반일 한 칸. 기획 보고서 §5 "중복 방지".
 *
 * 종일 확정은 오전·오후 두 행이 된다.
 * (slotDate, slotHalf, slotSeq) 에 유니크 제약이 걸려 있어 같은 칸이 두 번 확정될 수 없다.
 * 응용 계층의 검사만 믿으면 두 관리자가 같은 순간에 승인할 때 둘 다 통과한다.
 *
 * slotSeq 는 0 … (수용 건수 − 1) 이다.
 */
@Entity
@Table(name = "analysis_booking_slot")
@Getter
@Setter
public class AnalysisBookingSlot {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "slot_id")
	private Long slotId;

	@Column(name = "slot_date", nullable = false)
	private LocalDate slotDate;

	/** MORNING 또는 AFTERNOON 만 들어간다. FULL_DAY 는 두 행으로 쪼개 넣는다 */
	@Enumerated(EnumType.STRING)
	@Column(name = "slot_half", nullable = false, length = 20)
	private SlotKind slotHalf;

	@Column(name = "slot_seq", nullable = false)
	private int slotSeq;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "booking_id", nullable = false)
	private AnalysisBooking booking;

	@Column(name = "created_at", updatable = false)
	private LocalDateTime createdAt;

	@PrePersist
	protected void onCreate() {
		this.createdAt = LocalDateTime.now(BookingClockConfig.SEOUL);
	}
}
