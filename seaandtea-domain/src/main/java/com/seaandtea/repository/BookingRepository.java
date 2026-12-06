package com.seaandtea.repository;

import com.seaandtea.entity.Booking;
import com.seaandtea.entity.Booking.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByTouristId(Long touristId);

    List<Booking> findByTouristIdOrderByCreatedAtDesc(Long touristId);

    @Query("SELECT b FROM Booking b JOIN FETCH b.tour JOIN FETCH b.tourist JOIN FETCH b.guide g JOIN FETCH g.user ORDER BY b.createdAt DESC")
    List<Booking> findAllForAdmin();

    @Query("SELECT COALESCE(SUM(b.numberOfPeople), 0) FROM Booking b WHERE b.tour.id = :tourId AND b.bookingDate = :date AND b.status IN :statuses")
    Long sumPeopleOnDate(
            @Param("tourId") Long tourId,
            @Param("date") LocalDate date,
            @Param("statuses") Collection<BookingStatus> statuses);

    @Query("SELECT b.bookingDate, COALESCE(SUM(b.numberOfPeople), 0) FROM Booking b WHERE b.tour.id = :tourId AND b.bookingDate BETWEEN :from AND :to AND b.status IN :statuses GROUP BY b.bookingDate")
    List<Object[]> sumPeopleBetween(
            @Param("tourId") Long tourId,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("statuses") Collection<BookingStatus> statuses);

    List<Booking> findByGuideId(Long guideId);

    List<Booking> findByAssignedGuideId(Long assignedGuideId);

    List<Booking> findByAgencyId(Long agencyId);

    @Query("SELECT b.tour.id, COUNT(b) FROM Booking b WHERE b.tour.id IN :tourIds GROUP BY b.tour.id")
    List<Object[]> countBookingsByTourIds(@Param("tourIds") Collection<Long> tourIds);

    Optional<Booking> findByIdAndTouristId(Long id, Long touristId);

    @Query("SELECT b FROM Booking b WHERE b.id = :id AND b.status = :status")
    Optional<Booking> findByIdAndStatus(@Param("id") Long id, @Param("status") BookingStatus status);

    @Query("SELECT b FROM Booking b WHERE b.id = :id AND b.tourist.id = :touristId AND b.status = :status")
    Optional<Booking> findByIdAndTouristIdAndStatus(
            @Param("id") Long id,
            @Param("touristId") Long touristId,
            @Param("status") BookingStatus status);

    Optional<Booking> findByReference(String reference);

    @Query("SELECT b FROM Booking b WHERE b.tourist.id = :touristId AND b.tour.id = :tourId AND b.bookingDate = :date AND b.status IN :statuses")
    List<Booking> findOpenForTouristTourDate(
            @Param("touristId") Long touristId,
            @Param("tourId") Long tourId,
            @Param("date") LocalDate date,
            @Param("statuses") Collection<BookingStatus> statuses);
}
