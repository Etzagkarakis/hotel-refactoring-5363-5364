package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class StayServiceTest {

	private ReservationRepository reservations;
	private StayService stayService;
	private Room room;
	private Guest guest;

	@BeforeEach
	void setup() {
		RoomRepository rooms = mock(RoomRepository.class);
		GuestRepository guests = mock(GuestRepository.class);
		reservations = mock(ReservationRepository.class);
		PaymentRepository payments = mock(PaymentRepository.class);
		EventRepository events = mock(EventRepository.class);

		AuditService auditService = new AuditService(events);
		NotificationService notificationService = new NotificationService();
		ReservationValidator validator = new ReservationValidator();
		RoomService roomService = new RoomService(rooms, auditService);
		GuestService guestService = new GuestService(guests, auditService, notificationService);
		PaymentService paymentService = new PaymentService(payments, reservations, auditService, notificationService);

		stayService = new StayService(
				reservations, validator, roomService, guestService, paymentService, auditService,
				notificationService);

		room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");

		when(reservations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(guests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(rooms.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(payments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void checksInOnArrivalWhenRoomCleanAndInspected() {
		Reservation arrivingToday = sampleStayReservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		when(reservations.findById(5L)).thenReturn(Optional.of(arrivingToday));

		assertThrows(IllegalStateException.class, () -> stayService.checkIn(5L,
				new CheckInRequest(2, 0, "DOC12345", false, null, "reception", false)));

		room.markDirty();
		assertThrows(IllegalStateException.class, () -> stayService.checkIn(5L,
				new CheckInRequest(2, 0, "DOC12345", true, null, "reception", false)));

		room.markClean();
		stayService.checkIn(5L, new CheckInRequest(2, 0, "DOC99999", true, "early luggage", "reception", true));

		assertEquals(ReservationStatus.CHECKED_IN, arrivingToday.getReservationStatus());
		assertEquals("DOC99999", guest.getIdentityDocumentNumber());
		assertFalse(room.isRoomClean());
	}

	@Test
	void checksOutSettlesExtraChargesAndAwardsLoyaltyPoints() {
		Reservation checkedIn = sampleStayReservation(ReservationStatus.CHECKED_IN, new BigDecimal("200.00"));
		checkedIn.getBilling().setTotalPaidAmount(new BigDecimal("200.00"));
		checkedIn.getBilling().setPaymentStatus(PaymentStatus.PAID);
		when(reservations.findById(5L)).thenReturn(Optional.of(checkedIn));

		stayService.checkOut(5L, new CheckOutRequest(
				new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"), "CARD", "OUT-1", "test", false));

		assertEquals(0, new BigDecimal("215").compareTo(checkedIn.getBilling().getTotalReservationAmount()));
		assertEquals(ReservationStatus.CHECKED_OUT, checkedIn.getReservationStatus());
		assertEquals(1, guest.getNumberOfPreviousStays());
		assertEquals(21, guest.getLoyaltyPoints());
	}

	private Reservation sampleStayReservation(ReservationStatus status, BigDecimal total) {
		Reservation r = new Reservation();
		r.setReservationGuest(guest);
		r.setReservationRoom(room);
		r.setReservationCode("RSV-STAY");
		r.setBookingSource(BookingSource.DIRECT);
		r.setReservationStatus(status);
		r.getBilling().setPaymentStatus(PaymentStatus.UNPAID);
		r.getBilling().setTotalPaidAmount(BigDecimal.ZERO);
		r.getBilling().setTotalReservationAmount(total);
		r.getBilling().setRoomAmount(total);
		r.getStay().setCheckInDate(LocalDate.now());
		r.getStay().setCheckOutDate(LocalDate.now().plusDays(2));
		return r;
	}
}
