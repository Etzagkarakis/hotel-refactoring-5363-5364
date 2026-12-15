package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.junit.jupiter.api.*;
import org.mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HotelManagerTest {

	RoomRepository rooms = mock(RoomRepository.class);
	GuestRepository guests = mock(GuestRepository.class);
	ReservationRepository reservations = mock(ReservationRepository.class);
	PaymentRepository payments = mock(PaymentRepository.class);
	EventRepository events = mock(EventRepository.class);
	HotelManager manager;

	Room room;
	Guest guest;

	@BeforeEach
	void setup() {
		manager = new HotelManager(rooms, guests, reservations, payments, events);
		room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
		when(rooms.findById(1L)).thenReturn(Optional.of(room));
		when(guests.findById(1L)).thenReturn(Optional.of(guest));
		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of());
		when(reservations.save(any())).thenAnswer(x -> x.getArgument(0));
		when(guests.save(any())).thenAnswer(x -> x.getArgument(0));
		when(payments.save(any())).thenAnswer(x -> x.getArgument(0));

	}

	@Test
	void rejectsDepartureBeforeArrival() {
		IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> manager.quoteReservation(1L,
				LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 3), 1, 0, false, false, false, null, false));
		assertTrue(e.getMessage().contains("Check-out"));

	}

	@Test
	void rejectsCapacityOverflow() {
		assertThrows(IllegalArgumentException.class, () -> manager.quoteReservation(1L, LocalDate.of(2027, 1, 4),
				LocalDate.of(2027, 1, 6), 2, 1, false, false, false, null, false));

	}

	@Test
	void calculatesTwoOrdinaryWeekNights() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("200.00"), result);

	}

	@Test
	void addsBreakfastPerPersonPerNight() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 2, 0, true,
				false, false, null, false);
		assertEquals(new BigDecimal("248.00"), result);

	}

	@Test
	void appliesVipDiscountToRoomAndExtras() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3), 1, 0, true,
				false, false, null, true);
		assertEquals(new BigDecimal("201.60"), result);

	}

	@Test
	void includesFridayWeekendSurcharge() {
		BigDecimal result = manager.quoteReservation(1L, LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("115.00"), result);

	}

	@Test
	void detectsOverlappingReservation() {
		when(reservations.overlapping(anyLong(), any(), any())).thenReturn(List.of(new Reservation()));
		assertThrows(IllegalStateException.class,
				() -> manager.createReservation(1L, 1L, LocalDate.now().plusDays(5), LocalDate.now().plusDays(7), 1, 0,
						false, false, false, null, "DIRECT", null, BigDecimal.ZERO, "CARD", "test", false));

	}

	@Test
	void createsPendingReservationWithoutDeposit() {
		Reservation result = manager.createReservation(1L, 1L, LocalDate.now().plusDays(30),
				LocalDate.now().plusDays(32), 1, 0, false, false, false, "quiet", "DIRECT", null, BigDecimal.ZERO,
				"CARD", "test", true);
		assertEquals(ReservationStatus.PENDING, result.getReservationStatus());
		assertEquals(PaymentStatus.UNPAID, result.getBilling().getPaymentStatus());
		assertEquals(BigDecimal.ZERO, result.getBilling().getTotalPaidAmount());
		assertEquals(1, manager.outbox().size());
		verify(events).save(any(HotelEvent.class));

	}

	@Test
	void paymentConfirmsPendingReservation() {
		Reservation r = reservation(ReservationStatus.PENDING, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.recordPayment(5L, new BigDecimal("50"), "CARD", "TX-1", "test", false);
		assertEquals(ReservationStatus.CONFIRMED, r.getReservationStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, r.getBilling().getPaymentStatus());
		assertEquals(new BigDecimal("50"), r.getBilling().getTotalPaidAmount());

	}

	@Test
	void fullPaymentMarksReservationPaid() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		r.getBilling().setTotalPaidAmount(new BigDecimal("50"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.recordPayment(5L, new BigDecimal("150"), "CASH", "RCPT-1", "test", false);
		assertEquals(PaymentStatus.PAID, r.getBilling().getPaymentStatus());

	}

	@Test
	void cannotCancelCheckedInStay() {
		Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		assertThrows(IllegalStateException.class,
				() -> manager.cancelReservation(5L, "changed plans", false, true, "test", false));

	}

	@Test
	void cancellationRequiresMeaningfulReason() {
		Reservation r = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		assertThrows(IllegalArgumentException.class,
				() -> manager.cancelReservation(5L, "no", false, true, "test", false));

	}

	@Test
	void checkoutAddsChargesAndLoyaltyPoints() {
		Reservation r = reservation(ReservationStatus.CHECKED_IN, new BigDecimal("200"));
		r.getBilling().setTotalPaidAmount(new BigDecimal("200"));
		r.getBilling().setPaymentStatus(PaymentStatus.PAID);
		when(reservations.findById(5L)).thenReturn(Optional.of(r));
		manager.checkOut(5L, new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("5"), "CARD", "OUT-1", "test",
				false);
		assertEquals(new BigDecimal("215"), r.getBilling().getTotalReservationAmount());
		assertEquals(ReservationStatus.CHECKED_OUT, r.getReservationStatus());
		assertEquals(1, guest.getNumberOfPreviousStays());
		assertEquals(21, guest.getLoyaltyPoints());

	}

	@Test
	void reportRejectsReversedPeriod() {
		assertThrows(IllegalArgumentException.class, () -> manager.managementReport(LocalDate.of(2027, 2, 2),
				LocalDate.of(2027, 2, 1), false, true, "TEXT"));

	}

	@Test
	void calculatesSeasonalRatesExtrasPromoAndLongStayDiscounts() {
		BigDecimal peak = manager.quoteReservation(1L, LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 6), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("140.00"), peak);

		BigDecimal shoulder = manager.quoteReservation(1L, LocalDate.of(2027, 6, 7), LocalDate.of(2027, 6, 8), 1, 0,
				false, false, false, null, false);
		assertEquals(new BigDecimal("120.00"), shoulder);

		BigDecimal sevenNights = manager.quoteReservation(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 8), 1, 0,
				false, true, true, "SUMMER10", false);
		assertEquals(new BigDecimal("706.90"), sevenNights);
	}

	@Test
	void createsConfirmedReservationWhenDepositProvided() {
		Reservation result = manager.createReservation(1L, 1L, LocalDate.now().plusDays(15),
				LocalDate.now().plusDays(17), 2, 0, false, false, false, null, "DIRECT", null,
				new BigDecimal("50.00"), "CARD", "reception", false);

		assertEquals(ReservationStatus.CONFIRMED, result.getReservationStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, result.getBilling().getPaymentStatus());
		assertEquals(new BigDecimal("50.00"), result.getBilling().getTotalPaidAmount());
		verify(payments).save(any(PaymentTransaction.class));
	}

	@Test
	void rejectsInactiveRoomAndPastCheckInOnCreate() {
		assertThrows(IllegalArgumentException.class,
				() -> manager.createReservation(1L, 1L, LocalDate.now().minusDays(1), LocalDate.now().plusDays(2), 1, 0,
						false, false, false, null, "DIRECT", null, BigDecimal.ZERO, "CARD", "test", false));

		room.setActive(false);
		assertThrows(IllegalStateException.class,
				() -> manager.createReservation(1L, 1L, LocalDate.now().plusDays(5), LocalDate.now().plusDays(7), 1, 0,
						false, false, false, null, "DIRECT", null, BigDecimal.ZERO, "CARD", "test", false));
	}

	@Test
	void updatesReservationAndIgnoresSelfInOverlapCheck() {
		Reservation existing = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		existing.setReservationId(5L);
		when(reservations.findById(5L)).thenReturn(Optional.of(existing));
		when(reservations.overlapping(eq(1L), any(), any())).thenReturn(List.of(existing));

		Reservation updated = manager.updateReservation(5L, 1L, LocalDate.now().plusDays(20),
				LocalDate.now().plusDays(23), 2, 0, true, true, false, "  late arrival  ", "PHONE", null, "reception",
				true);

		assertEquals("late arrival", updated.getExtras().getSpecialRequests());
		assertEquals("PHONE", updated.getBilling().getBookingSource());
		assertEquals(1, manager.outbox().size());

		Reservation other = new Reservation();
		other.setReservationId(99L);
		when(reservations.overlapping(eq(1L), any(), any())).thenReturn(List.of(other));
		assertThrows(IllegalStateException.class,
				() -> manager.updateReservation(5L, 1L, LocalDate.now().plusDays(20), LocalDate.now().plusDays(23), 1,
						0, false, false, false, null, "DIRECT", null, "reception", false));
	}

	@Test
	void appliesCancellationFeeTiersAndRefundsBalance() {
		// 2 days before arrival: 50% fee of 200 = 100, paid 180 -> refund 80
		Reservation twoDaysOut = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		twoDaysOut.getStay().setCheckInDate(LocalDate.now().plusDays(2));
		twoDaysOut.getStay().setCheckOutDate(LocalDate.now().plusDays(4));
		twoDaysOut.getBilling().setTotalPaidAmount(new BigDecimal("180.00"));
		when(reservations.findById(10L)).thenReturn(Optional.of(twoDaysOut));

		manager.cancelReservation(10L, "emergency trip change", false, true, "reception", true);
		assertEquals(ReservationStatus.CANCELLED, twoDaysOut.getReservationStatus());
		assertEquals(PaymentStatus.REFUNDED, twoDaysOut.getBilling().getPaymentStatus());
		assertEquals(0, new BigDecimal("100.00").compareTo(twoDaysOut.getBilling().getTotalPaidAmount()));

		// 5 days before arrival (2-night stay, roomAmount 200): 1 night fee = 100, paid 150 -> refund 50
		Reservation fiveDaysOut = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		fiveDaysOut.getStay().setCheckInDate(LocalDate.now().plusDays(5));
		fiveDaysOut.getStay().setCheckOutDate(LocalDate.now().plusDays(7));
		fiveDaysOut.getBilling().setTotalPaidAmount(new BigDecimal("150.00"));
		when(reservations.findById(11L)).thenReturn(Optional.of(fiveDaysOut));

		manager.cancelReservation(11L, "schedule conflict", false, true, "reception", false);
		assertEquals(0, new BigDecimal("100.00").compareTo(fiveDaysOut.getBilling().getTotalPaidAmount()));

		// Same-day cancellation with waiveFee = true: 0 fee, full refund
		Reservation sameDayWaived = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		sameDayWaived.getStay().setCheckInDate(LocalDate.now());
		sameDayWaived.getStay().setCheckOutDate(LocalDate.now().plusDays(2));
		sameDayWaived.getBilling().setTotalPaidAmount(new BigDecimal("120.00"));
		when(reservations.findById(12L)).thenReturn(Optional.of(sameDayWaived));

		manager.cancelReservation(12L, "medical waiver approved", true, true, "manager", false);
		assertEquals(0, BigDecimal.ZERO.compareTo(sameDayWaived.getBilling().getTotalPaidAmount()));
	}

	@Test
	void checkInValidatesArrivalAndCleanRoomAndMarksRoomDirty() {
		Reservation arrivingToday = reservation(ReservationStatus.CONFIRMED, new BigDecimal("200.00"));
		arrivingToday.getStay().setCheckInDate(LocalDate.now());
		arrivingToday.getStay().setCheckOutDate(LocalDate.now().plusDays(2));
		when(reservations.findById(5L)).thenReturn(Optional.of(arrivingToday));

		assertThrows(IllegalStateException.class,
				() -> manager.checkIn(5L, 2, 0, "DOC12345", false, null, "reception", false));

		room.setRoomClean(false);
		assertThrows(IllegalStateException.class,
				() -> manager.checkIn(5L, 2, 0, "DOC12345", true, null, "reception", false));

		room.setRoomClean(true);
		manager.checkIn(5L, 2, 0, "DOC99999", true, "early luggage", "reception", true);
		assertEquals(ReservationStatus.CHECKED_IN, arrivingToday.getReservationStatus());
		assertNotNull(arrivingToday.getStay().getTimeGuestCheckedIn());
		assertEquals("DOC99999", guest.getIdentityDocumentNumber());
		assertFalse(room.isRoomClean());
	}

	@Test
	void guestCreateUpdateSearchCleanAndReportBehaviorsWork() {
		when(guests.findByGuestEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
		Guest created = manager.createGuest("  Anna ", " Georgiou ", "NEW@example.com", "+30 6900000099", "Greece",
				"ID777", true, "reception", true);
		assertEquals("Anna", created.getGuestFirstName());
		assertEquals("new@example.com", created.getGuestEmail());
		assertTrue(created.isVipStatus());

		created.setGuestId(7L);
		when(guests.findById(7L)).thenReturn(Optional.of(created));
		when(guests.findByGuestEmailIgnoreCase("new@example.com")).thenReturn(Optional.of(created));
		Guest updated = manager.updateGuest(7L, "Anna", "Georgiou", "new@example.com", "+30 6900000099", "Greece",
				"ID888", false, "reception", false);
		assertEquals("ID888", updated.getIdentityDocumentNumber());
		assertFalse(updated.isVipStatus());

		room.setRoomClean(false);
		assertThrows(IllegalArgumentException.class, () -> manager.markRoomClean(1L, false, "housekeeping"));
		manager.markRoomClean(1L, true, "housekeeping");
		assertTrue(room.isRoomClean());

		Reservation active = reservation(ReservationStatus.CONFIRMED, new BigDecimal("300.00"));
		Reservation cancelled = reservation(ReservationStatus.CANCELLED, new BigDecimal("150.00"));
		cancelled.getBilling().setReservationCode("RSV-CANC");
		when(reservations.findAllByOrderByStayCheckInDateDesc()).thenReturn(List.of(active, cancelled));

		List<Reservation> unpaid = manager.searchReservations("maria", "ALL", null, null, "ALL", true);
		assertEquals(1, unpaid.size());
		assertEquals("RSV-X", unpaid.get(0).getBilling().getReservationCode());

		String csv = manager.managementReport(LocalDate.now(), LocalDate.now().plusDays(20), false, true, "CSV");
		assertTrue(csv.contains("code,guest,room,arrival,status,total"));
		assertTrue(csv.contains("RSV-X"));
		assertFalse(csv.contains("RSV-CANC"));

		String text = manager.managementReport(LocalDate.now(), LocalDate.now().plusDays(20), true, true, "TEXT");
		assertTrue(text.contains("Reservations: 2"));
		assertTrue(text.contains("Revenue: EUR 300.00"));
	}

	private Reservation reservation(ReservationStatus status, BigDecimal total) {
		Reservation r = new Reservation();
		r.setReservationGuest(guest);
		r.setReservationRoom(room);
		r.getBilling().setReservationCode("RSV-X");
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
