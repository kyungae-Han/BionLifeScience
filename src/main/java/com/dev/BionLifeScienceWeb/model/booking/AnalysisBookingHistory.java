package com.dev.BionLifeScienceWeb.model.booking;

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
 * 상태가 바뀐 기록 한 줄. 기획 보고서 §8 "예약 상태 이력".
 *
 * 반려·취소 사유와 바꾼 관리자를 남긴다. 고객이 접수한 첫 줄은 changedBy 가 비어 있다.
 */
@Entity
@Table(name = "analysis_booking_history")
@Getter
@Setter
public class AnalysisBookingHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "history_id")
	private Long historyId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "booking_id", nullable = false)
	private AnalysisBooking booking;

	@Enumerated(EnumType.STRING)
	@Column(name = "from_status", length = 20)
	private BookingStatus fromStatus;

	@Enumerated(EnumType.STRING)
	@Column(name = "to_status", nullable = false, length = 20)
	private BookingStatus toStatus;

	@Column(name = "reason", length = 500)
	private String reason;

	@Column(name = "changed_by", length = 100)
	private String changedBy;

	@Column(name = "created_at", updatable = false)
	private LocalDateTime createdAt;

	@PrePersist
	protected void onCreate() {
		this.createdAt = LocalDateTime.now(BookingClockConfig.SEOUL);
	}
}
