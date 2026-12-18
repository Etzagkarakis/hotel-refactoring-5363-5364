package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.Reservation;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Composes and queues simulated email notifications for guests.
 * Primary reason to change: guest communication templates, triggers, or delivery channels change.
 */
@Service
public class NotificationService {

	private final List<String> outbox = new CopyOnWriteArrayList<>();

	public void sendReservationConfirmation(Reservation reservation) {
		enqueue(reservation.getReservationGuest().getGuestEmail(),
				"Reservation " + reservation.getReservationCode(),
				"Stay " + reservation.getStay().getCheckInDate() + " to " + reservation.getStay().getCheckOutDate()
						+ ", total EUR " + reservation.getBilling().getTotalReservationAmount());
	}

	public void sendReservationUpdated(Reservation reservation, String changes) {
		enqueue(reservation.getReservationGuest().getGuestEmail(),
				"Reservation updated",
				changes);
	}

	public void sendReservationCancelled(Reservation reservation, BigDecimal fee, BigDecimal refundAmount) {
		enqueue(reservation.getReservationGuest().getGuestEmail(),
				"Reservation cancelled",
				"Cancellation fee EUR " + fee + ", refund EUR " + refundAmount);
	}

	public void sendCheckInWelcome(Reservation reservation) {
		enqueue(reservation.getReservationGuest().getGuestEmail(),
				"Welcome",
				"Welcome to our hotel. Room " + reservation.getReservationRoom().getRoomNumber());
	}

	public void sendCheckoutInvoice(Reservation reservation) {
		enqueue(reservation.getReservationGuest().getGuestEmail(),
				"Invoice " + reservation.getReservationCode(),
				"Total EUR " + reservation.getBilling().getTotalReservationAmount()
						+ ", paid EUR " + reservation.getBilling().getTotalPaidAmount());
	}

	public void sendPaymentReceipt(Reservation reservation, BigDecimal amount) {
		enqueue(reservation.getReservationGuest().getGuestEmail(),
				"Payment receipt",
				"Received EUR " + amount + " for " + reservation.getReservationCode());
	}

	public void sendGuestWelcome(Guest guest) {
		enqueue(guest.getGuestEmail(),
				"Welcome",
				"Welcome " + guest.getGuestFirstName());
	}

	public void sendGuestProfileUpdated(Guest guest) {
		enqueue(guest.getGuestEmail(),
				"Profile updated",
				"Your guest profile was updated");
	}

	public List<String> getOutboxMessages() {
		return List.copyOf(outbox);
	}

	public void clearOutbox() {
		outbox.clear();
	}

	private void enqueue(String recipient, String subject, String body) {
		outbox.add("TO=" + recipient + "|SUBJECT=" + subject + "|BODY=" + body);
	}
}
