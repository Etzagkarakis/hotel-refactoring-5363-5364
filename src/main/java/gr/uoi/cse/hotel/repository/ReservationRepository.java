package gr.uoi.cse.hotel.repository;

import gr.uoi.cse.hotel.model.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

	Optional<Reservation> findByReservationCode(String code);

	List<Reservation> findAllByOrderByStayCheckInDateDesc();

	@Query("select r from Reservation r where r.reservationRoom.roomId = :room and r.reservationStatus not in (gr.uoi.cse.hotel.model.ReservationStatus.CANCELLED, gr.uoi.cse.hotel.model.ReservationStatus.NO_SHOW) and r.stay.checkInDate < :out and r.stay.checkOutDate > :in")
	List<Reservation> overlapping(@Param("room") Long room, @Param("in") LocalDate in, @Param("out") LocalDate out);
}
