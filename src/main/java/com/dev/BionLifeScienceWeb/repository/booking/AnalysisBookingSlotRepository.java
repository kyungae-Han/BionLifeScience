package com.dev.BionLifeScienceWeb.repository.booking;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.dev.BionLifeScienceWeb.model.booking.AnalysisBookingSlot;
import com.dev.BionLifeScienceWeb.model.booking.SlotKind;

@Repository
public interface AnalysisBookingSlotRepository extends JpaRepository<AnalysisBookingSlot, Long> {

	/** 달력 한 달을 그릴 때 그 기간의 점유를 한 번에 읽는다 */
	List<AnalysisBookingSlot> findBySlotDateBetween(LocalDate from, LocalDate to);

	/** 그 칸에 이미 들어 있는 행들. 빈 slotSeq 를 찾는 데 쓴다 */
	List<AnalysisBookingSlot> findBySlotDateAndSlotHalf(LocalDate slotDate, SlotKind slotHalf);

	List<AnalysisBookingSlot> findByBooking_BookingId(Long bookingId);

	/**
	 * 일정 변경·취소 때 옛 점유를 푼다.
	 *
	 * 파생 메서드(deleteByBooking_BookingId)는 먼저 SELECT 한 뒤 행마다 DELETE 를 친다.
	 * 한 번에 지우도록 직접 적었다.
	 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from AnalysisBookingSlot s where s.booking.bookingId = :bookingId")
	int deleteByBookingId(@Param("bookingId") Long bookingId);
}
