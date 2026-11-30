package com.dev.BionLifeScienceWeb.repository.booking;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.dev.BionLifeScienceWeb.model.booking.AnalysisBookingHistory;

@Repository
public interface AnalysisBookingHistoryRepository extends JpaRepository<AnalysisBookingHistory, Long> {

	List<AnalysisBookingHistory> findByBooking_BookingIdOrderByHistoryIdAsc(Long bookingId);
}
