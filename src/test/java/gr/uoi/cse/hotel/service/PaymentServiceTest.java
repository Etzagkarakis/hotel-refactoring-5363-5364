package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

	private PaymentRepository payments;
	private ReservationRepository reservations;
	private NotificationService notificationService;
	private PaymentService paymentService;

	@BeforeEach
	void setup() {
		payments = mock(PaymentRepository.class);
		reservations = mock(ReservationRepository.class);
		EventRepository events = mock(EventRepository.class);
		notificationService = new NotificationService();
		paymentService = new PaymentService(payments, reservations, new AuditService(events), notificationService);

		when(payments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(reservations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void paymentConfirmsPendingReservationAndSendsReceipt() {
		Reservation reservation = sampleReservation(ReservationStatus.PENDING, new BigDecimal("200"));
		when(reservations.findById(5L)).thenReturn(Optional.of(reservation));

		paymentService.recordPayment(5L, new PaymentRequest(
				new BigDecimal("50"), "CARD", "TX-1", "test", true));

		assertEquals(ReservationStatus.CONFIRMED, reservation.getReservationStatus());
		assertEquals(PaymentStatus.PARTIALLY_PAID, reservation.getBilling().getPaymentStatus());
		assertEquals(new BigDecimal("50"), reservation.getBilling().getTotalPaidAmount());
		assertEquals(1, notificationService.getOutboxMessages().size());
	}

	@Test
	void fullPaymentMarksReservationPaidAndRejectsInvalidMethod() {
		Reservation reservation = sampleReservation(ReservationStatus.CONFIRMED, new BigDecimal("200"));
		reservation.getBilling().setTotalPaidAmount(new BigDecimal("50"));
		when(reservations.findById(5L)).thenReturn(Optional.of(reservation));

		paymentService.recordPayment(5L, new PaymentRequest(
				new BigDecimal("150"), "CASH", "RCPT-1", "test", false));
		assertEquals(PaymentStatus.PAID, reservation.getBilling().getPaymentStatus());

		assertThrows(IllegalArgumentException.class, () -> paymentService.recordPayment(5L,
				new PaymentRequest(new BigDecimal("10"), "REFUND", "BAD-1", "test", false)));
	}

	private Reservation sampleReservation(ReservationStatus status, BigDecimal total) {
		Guest guest = new Guest("Maria", "Doe", "maria@example.com", "6900000000", "Greece", "AA123");
		Room room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));
		Reservation r = new Reservation();
		r.setReservationGuest(guest);
		r.setReservationRoom(room);
		r.setReservationCode("RSV-X");
		r.setReservationStatus(status);
		r.getBilling().setPaymentStatus(PaymentStatus.UNPAID);
		r.getBilling().setTotalPaidAmount(BigDecimal.ZERO);
		r.getBilling().setTotalReservationAmount(total);
		r.getBilling().setRoomAmount(total);
		return r;
	}
}
