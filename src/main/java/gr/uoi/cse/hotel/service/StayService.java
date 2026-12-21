package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.CheckInRequest;
import gr.uoi.cse.hotel.dto.CheckOutRequest;
import gr.uoi.cse.hotel.dto.PaymentRequest;
import gr.uoi.cse.hotel.model.HotelEventAction;
import gr.uoi.cse.hotel.model.HotelEventType;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Executes front-desk guest arrival (check-in) and departure (check-out) workflows.
 * Primary reason to change: front-desk arrival/departure procedures, incidental checkout charges,
 * or post-stay housekeeping/loyalty updates change.
 */
@Service
@Transactional
public class StayService {

	private final ReservationRepository reservations;
	private final ReservationValidator validator;
	private final RoomService roomService;
	private final GuestService guestService;
	private final PaymentService paymentService;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public StayService(ReservationRepository reservations, ReservationValidator validator, RoomService roomService,
			GuestService guestService, PaymentService paymentService, AuditService auditService,
			NotificationService notificationService) {
		this.reservations = reservations;
		this.validator = validator;
		this.roomService = roomService;
		this.guestService = guestService;
		this.paymentService = paymentService;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public Reservation checkIn(Long reservationId, CheckInRequest request) {
		Reservation reservation = getReservation(reservationId);
		validator.validateCheckIn(reservation, request);

		reservation.markCheckedIn(request.getActualAdults(), request.getActualChildren(),
				request.getDocumentNumber(), LocalDateTime.now());
		reservations.save(reservation);
		guestService.saveGuest(reservation.getReservationGuest());
		roomService.saveRoom(reservation.getReservationRoom());

		int guestCount = request.getActualAdults() + request.getActualChildren();
		String cleanedNotes = (request.getNotes() == null || request.getNotes().isBlank())
				? null
				: request.getNotes().trim();
		auditService.recordEvent(HotelEventType.RESERVATION, reservationId, HotelEventAction.CHECKED_IN,
				request.getActor(), "guests=" + guestCount + ", notes=" + cleanedNotes);
		if (request.isSendWelcome()) {
			notificationService.sendCheckInWelcome(reservation);
		}
		return reservation;
	}

	public Reservation checkOut(Long reservationId, CheckOutRequest request) {
		Reservation reservation = getReservation(reservationId);
		validator.validateCheckOut(reservation, request);

		BigDecimal extraCharges = request.getMinibar().add(request.getDamages()).add(request.getLateFee());
		reservation.getBilling().addCharges(extraCharges);

		BigDecimal balance = reservation.getBilling().getRemainingBalance();
		if (balance.signum() > 0) {
			PaymentRequest settlement = new PaymentRequest(
					balance, request.getPaymentMethod(), request.getPaymentReference(), request.getActor(), false);
			paymentService.recordPayment(reservation, settlement);
		}

		reservation.markCheckedOut(LocalDateTime.now());
		reservations.save(reservation);
		roomService.saveRoom(reservation.getReservationRoom());
		guestService.saveGuest(reservation.getReservationGuest());

		auditService.recordEvent(HotelEventType.RESERVATION, reservationId, HotelEventAction.CHECKED_OUT,
				request.getActor(),
				"extra charges=" + extraCharges + ", total=" + reservation.getBilling().getTotalReservationAmount());
		if (request.isEmailInvoice()) {
			notificationService.sendCheckoutInvoice(reservation);
		}
		return reservation;
	}

	private Reservation getReservation(Long id) {
		return reservations.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}
}
