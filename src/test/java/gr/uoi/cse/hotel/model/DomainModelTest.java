package gr.uoi.cse.hotel.model;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class DomainModelTest {

	@Test
	void roomTracksCapacityAndCleanliness() {
		Room room = new Room("301", RoomType.SUITE, 3, new BigDecimal("200"));
		assertTrue(room.canAccommodate(3));
		assertFalse(room.canAccommodate(4));

		room.markDirty();
		assertFalse(room.isRoomClean());
		room.markClean();
		assertTrue(room.isRoomClean());
	}

	@Test
	void guestUpdatesProfileAndTracksCompletedStays() {
		Guest guest = new Guest();
		guest.updateProfile("  Elena ", " Rossi ", "ELENA@Example.com ", " ", " Italy ", " IT99887 ", true);

		assertEquals("Elena Rossi", guest.getGuestFullName());
		assertEquals("elena@example.com", guest.getGuestEmail());
		assertNull(guest.getGuestPhone());
		assertEquals("IT99887", guest.getIdentityDocumentNumber());
		assertTrue(guest.isVipStatus());

		guest.recordCompletedStay(new BigDecimal("245.00"));
		assertEquals(1, guest.getNumberOfPreviousStays());
		assertEquals(24, guest.getLoyaltyPoints());
	}

	@Test
	void stayDetailsCalculatesNightsAndDateOverlap() {
		StayDetails stay = new StayDetails();
		stay.setCheckInDate(LocalDate.of(2027, 5, 10));
		stay.setCheckOutDate(LocalDate.of(2027, 5, 14));

		assertEquals(4, stay.getNights());
		assertTrue(stay.overlapsDateRange(LocalDate.of(2027, 5, 12), LocalDate.of(2027, 5, 20)));
		assertFalse(stay.overlapsDateRange(LocalDate.of(2027, 5, 15), LocalDate.of(2027, 5, 20)));
	}

	@Test
	void reservationUpdatesStatusAndAccountingOnLifecycleActions() {
		Guest guest = new Guest("Maria", "Nikolaou", "maria@example.com", "+30 6900000001", "Greece", "AA12345");
		Room room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		Reservation reservation = new Reservation();
		reservation.setReservationCode("RSV-100");
		reservation.setBookingSource(BookingSource.DIRECT);
		reservation.setReservationGuest(guest);
		reservation.setReservationRoom(room);
		reservation.setReservationStatus(ReservationStatus.PENDING);
		reservation.getBilling().initializeForNewReservation(
				PriceBreakdown.of(new BigDecimal("200"), new BigDecimal("20"), new BigDecimal("10")));

		assertEquals(new BigDecimal("210.00"), reservation.getBilling().getTotalReservationAmount());
		assertTrue(reservation.matchesQuery("nikolaou"));

		reservation.recordPayment(new BigDecimal("100.00"));
		assertEquals(ReservationStatus.CONFIRMED, reservation.getReservationStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, reservation.getBilling().getPaymentStatus());
		assertEquals(new BigDecimal("110.00"), reservation.getBilling().getRemainingBalance());

		LocalDateTime now = LocalDateTime.of(2027, 6, 10, 14, 0);
		reservation.markCheckedIn(2, 0, "GR123456", now);
		assertEquals(ReservationStatus.CHECKED_IN, reservation.getReservationStatus());
		assertFalse(room.isRoomClean());

		reservation.getBilling().addCharges(new BigDecimal("20.00"));
		reservation.recordPayment(new BigDecimal("130.00"));
		reservation.markCheckedOut(now.plusDays(2));

		assertEquals(ReservationStatus.CHECKED_OUT, reservation.getReservationStatus());
		assertEquals(PaymentStatus.PAID, reservation.getBilling().getPaymentStatus());
		assertEquals(1, guest.getNumberOfPreviousStays());
		assertEquals(23, guest.getLoyaltyPoints());
	}
}
