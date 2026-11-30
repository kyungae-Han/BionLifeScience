package com.dev.BionLifeScienceWeb.repository.booking;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.dev.BionLifeScienceWeb.model.booking.AnalysisBooking;
import com.dev.BionLifeScienceWeb.model.booking.BookingStatus;
import com.dev.BionLifeScienceWeb.model.booking.BookingType;

@Repository
public interface AnalysisBookingRepository extends JpaRepository<AnalysisBooking, Long> {

	/** 같은 요청이 두 번 와도 한 건만 들어가게 하는 멱등 검사 */
	Optional<AnalysisBooking> findByIdempotencyKey(String idempotencyKey);

	/** iCal 피드와 관리자 달력. 확정 뒤 단계만 넘겨 쓴다 */
	List<AnalysisBooking> findByStatusInAndConfirmedDateBetweenOrderByConfirmedDateAscConfirmedSlotAsc(
			Collection<BookingStatus> statuses, LocalDate from, LocalDate to);

	/**
	 * 관리자 목록. 걸개가 비면 그 조건을 건너뛴다.
	 *
	 * 예약번호는 컬럼이 아니라 아이디로 만들어 쓰는 값이다. 그래서 번호로 검색할 때는
	 * 서비스에서 아이디를 뽑아 keywordId 로 넘긴다. JPQL 에서 파생 값을 비교할 수는 없다.
	 *
	 * 아직 손대지 않은 건(접수·검토 중·견적 안내)이 맨 위로 올라온다.
	 * 담당자가 들어와서 할 일이 그것이기 때문이다.
	 * 정렬이 쿼리 안에 있으므로 **Pageable 에 정렬을 넣지 않는다** (넣으면 두 번 붙는다).
	 */
	@Query("""
			SELECT b FROM AnalysisBooking b
			WHERE (:status IS NULL OR b.status = :status)
			  AND (:type   IS NULL OR b.bookingType = :type)
			  AND (:from   IS NULL OR b.createdAt >= :from)
			  AND (:to     IS NULL OR b.createdAt <= :to)
			  AND (:keyword IS NULL
			       OR b.applicantName LIKE %:keyword%
			       OR b.companyName   LIKE %:keyword%
			       OR b.bookingId = :keywordId)
			ORDER BY CASE WHEN b.status IN (
			             com.dev.BionLifeScienceWeb.model.booking.BookingStatus.RECEIVED,
			             com.dev.BionLifeScienceWeb.model.booking.BookingStatus.REVIEWING,
			             com.dev.BionLifeScienceWeb.model.booking.BookingStatus.QUOTED)
			         THEN 0 ELSE 1 END ASC,
			         b.bookingId DESC
			""")
	Page<AnalysisBooking> search(@Param("status") BookingStatus status,
			@Param("type") BookingType type,
			@Param("from") LocalDateTime from,
			@Param("to") LocalDateTime to,
			@Param("keyword") String keyword,
			@Param("keywordId") Long keywordId,
			Pageable pageable);

	long countByStatus(BookingStatus status);
}
