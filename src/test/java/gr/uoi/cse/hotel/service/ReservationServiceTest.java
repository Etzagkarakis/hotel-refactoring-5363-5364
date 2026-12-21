package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReservationServiceTest {

	private RoomRepository rooms;
	private GuestRepository guests;
	private ReservationRepository reservations;
	private PaymentRepository payments;
	private EventRepository events;
	private NotificationService notificationService;
	private ReservationService reservationService;

	private Room room;
	private Guest guest;

	@BeforeEach
	void setup() {
		rooms = mock(RoomRepository.class);
		guests = mock(GuestRepository.class);
		reservations = mock(ReservationRepository.class);
		payments = mock(PaymentRepository.class);
		events = mock(EventRepository.class);

		AuditService auditService = new AuditService(events);
		notificationService = new NotificationService();
		ReservationValidator validator = new ReservationValidator();
		RoomService roomService = new RoomService(rooms, auditService);
		PricingService pricingService = new PricingService(roomService);
		GuestService guestService = new GuestService(guests, auditService, notificationService);
		PaymentService paymentService = new PaymentService(payments, reservations, auditService, notificationService);

		reservationService = new ReservationService(
				reservations, validator, roomService, guestService, pricingService, paymentService,
				auditService, notificationService);

		room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");

		when(rooms.findById(1L)).thenReturn(Optional.of(room));
		when(guests.findById(1L)).thenReturn(Optional.of(guest));
		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of());
		when(reservations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(payments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void detectsOverlappingInactiveRoomAndPastDatesOnCreate() {
		assertThrows(IllegalArgumentException.class, () -> reservationService.createReservation(
				new CreateReservationRequest(1L, 1L, LocalDate.now().minusDays(1), LocalDate.now().plusDays(2),
						1, 0, false, false, false, null, "DIRECT", null, BigDecimal.ZERO, "CARD", "test", false)));

		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of(new Reservation()));
		assertThrows(IllegalStateException.class, () -> reservationService.createReservation(
				new CreateReservationRequest(1L, 1L, LocalDate.now().plusDays(5), LocalDate.now().plusDays(7),
						1, 0, false, false, false, null, "DIRECT", null, BigDecimal.ZERO, "CARD", "test", false)));

		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of());
		room.setActive(false);
		assertThrows(IllegalStateException.class, () -> reservationService.createReservation(
				new CreateReservationRequest(1L, 1L, LocalDate.now().plusDays(5), LocalDate.now().plusDays(7),
						1, 0, false, false, false, null, "DIRECT", null, BigDecimal.ZERO, "CARD", "test", false)));
	}

	@Test
	void createsPendingOrConfirmedReservationDependingOnDeposit() {
		Reservation pending = reservationService.createReservation(new CreateReservationRequest(
				1L, 1L, LocalDate.now().plusDays(30), LocalDate.now().plusDays(32),
				1, 0, false, false, false, "quiet", "DIRECT", null, BigDecimal.ZERO, "CARD", "test", true));

		assertEquals(ReservationStatus.PENDING, pending.getReservationStatus());
		assertEquals(PaymentStatus.UNPAID, pending.getBilling().getPaymentStatus());
		assertEquals(1, notificationService.getOutboxMessages().size());
		verify(events).save(any(HotelEvent.class));

		Reservation confirmed = reservationService.createReservation(new CreateReservationRequest(
				1L, 1L, LocalDate.now().plusDays(15), LocalDate.now().plusDays(17),
				2, 0, false, false, false, null, "DIRECT", null, new BigDecimal("50.00"), "CARD", "reception", false));

		assertEquals(ReservationStatus.CONFIRMED, confirmed.getReservationStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, confirmed.getBilling().getPaymentStatus());
		assertEquals(new BigDecimal("50.00"), confirmed.getBilling().getTotalPaidAmount());
	}

	@Test
	void updatesReservationAndIgnoresSelfInOverlapCheck() {
		Reservation existing = sampleReservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		existing.setReservationId(5L);
		when(reservations.findById(5L)).thenReturn(Optional.of(existing));
		when(reservations.overlapping(eq(1L), any(), any())).thenReturn(List.of(existing));

		Reservation updated = reservationService.updateReservation(5L, new UpdateReservationRequest(
				1L, LocalDate.now().plusDays(20), LocalDate.now().plusDays(23),
				2, 0, true, true, false, "  late arrival  ", "PHONE", null, "reception", true));

		assertEquals("late arrival", updated.getExtras().getSpecialRequests());
		assertEquals(BookingSource.PHONE, updated.getBookingSource());
		assertEquals(1, notificationService.getOutboxMessages().size());

		Reservation other = new Reservation();
		other.setReservationId(99L);
		when(reservations.overlapping(eq(1L), any(), any())).thenReturn(List.of(other));

		assertThrows(IllegalStateException.class, () -> reservationService.updateReservation(5L,
				new UpdateReservationRequest(1L, LocalDate.now().plusDays(20), LocalDate.now().plusDays(23),
						1, 0, false, false, false, null, "DIRECT", null, "reception", false)));
	}

	@Test
	void cancelsReservationAppliesFeeTiersAndRejectsInvalidCancellation() {
		Reservation checkedIn = sampleReservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		when(reservations.findById(1L)).thenReturn(Optional.of(checkedIn));
		assertThrows(IllegalStateException.class, () -> reservationService.cancelReservation(1L,
				new CancelReservationRequest("changed plans", false, true, "test", false)));

		Reservation shortReason = sampleReservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		when(reservations.findById(2L)).thenReturn(Optional.of(shortReason));
		assertThrows(IllegalArgumentException.class, () -> reservationService.cancelReservation(2L,
				new CancelReservationRequest("no", false, true, "test", false)));

		Reservation twoDaysOut = sampleReservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		twoDaysOut.getStay().setCheckInDate(LocalDate.now().plusDays(2));
		twoDaysOut.getStay().setCheckOutDate(LocalDate.now().plusDays(4));
		twoDaysOut.getBilling().setTotalPaidAmount(new BigDecimal("180.00"));
		when(reservations.findById(10L)).thenReturn(Optional.of(twoDaysOut));

		reservationService.cancelReservation(10L,
				new CancelReservationRequest("emergency trip change", false, true, "reception", true));
		assertEquals(ReservationStatus.CANCELLED, twoDaysOut.getReservationStatus());
		assertEquals(PaymentStatus.REFUNDED, twoDaysOut.getBilling().getPaymentStatus());
		assertEquals(0, new BigDecimal("100.00").compareTo(twoDaysOut.getBilling().getTotalPaidAmount()));
	}

	@Test
	void searchesReservationsUsingCriteriaObject() {
		Reservation active = sampleReservation(ReservationStatus.CONFIRMED, new BigDecimal("300.00"));
		Reservation cancelled = sampleReservation(ReservationStatus.CANCELLED, new BigDecimal("150.00"));
		cancelled.setReservationCode("RSV-CANC");
		when(reservations.findAllByOrderByStayCheckInDateDesc()).thenReturn(List.of(active, cancelled));

		List<Reservation> unpaid = reservationService.searchReservations(
				new ReservationSearchCriteria("maria", "ALL", null, null, "ALL", true));
		assertEquals(1, unpaid.size());
		assertEquals("RSV-X", unpaid.get(0).getReservationCode());
	}

	private Reservation sampleReservation(ReservationStatus status, BigDecimal total) {
		Reservation r = new Reservation();
		r.setReservationGuest(guest);
		r.setReservationRoom(room);
		r.setReservationCode("RSV-X");
		r.setBookingSource(BookingSource.DIRECT);
		r.setReservationStatus(status);
		r.getBilling().setPaymentStatus(PaymentStatus.UNPAID);
		r.getBilling().setTotalPaidAmount(BigDecimal.ZERO);
		r.getBilling().setTotalReservationAmount(total);
		r.getBilling().setRoomAmount(total);
		r.getStay().setCheckInDate(LocalDate.now().plusDays(10));
		r.getStay().setCheckOutDate(LocalDate.now().plusDays(12));
		return r;
	}
}
