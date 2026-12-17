package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "reservations")
@Getter
@Setter
@NoArgsConstructor
public class Reservation {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long reservationId;

	@Column(unique = true)
	private String reservationCode;

	@Enumerated(EnumType.STRING)
	private BookingSource bookingSource;

	@ManyToOne(optional = false)
	private Guest reservationGuest;

	@ManyToOne(optional = false)
	private Room reservationRoom;

	@Enumerated(EnumType.STRING)
	private ReservationStatus reservationStatus;

	@Embedded
	private StayDetails stay = new StayDetails();

	@Embedded
	private ReservationExtras extras = new ReservationExtras();

	@Embedded
	private ReservationAccountingDetails billing = new ReservationAccountingDetails();

	@Embedded
	private AuditTimestamps timestamps = new AuditTimestamps();

	public void recordPayment(BigDecimal amount) {
		billing.recordPayment(amount);
		if (reservationStatus == ReservationStatus.PENDING) {
			reservationStatus = ReservationStatus.CONFIRMED;
		}
	}

	public void markCheckedIn(int actualAdults, int actualChildren, String documentNumber, LocalDateTime now) {
		stay.setAdults(actualAdults);
		stay.setChildren(actualChildren);
		stay.setTimeGuestCheckedIn(now);
		reservationGuest.setIdentityDocumentNumber(documentNumber.trim());
		reservationRoom.markDirty();
		reservationStatus = ReservationStatus.CHECKED_IN;
		timestamps.markUpdated(now);
	}

	public void markCheckedOut(LocalDateTime now) {
		reservationStatus = ReservationStatus.CHECKED_OUT;
		stay.setTimeGuestCheckedOut(now);
		reservationRoom.markDirty();
		reservationGuest.recordCompletedStay(billing.getTotalReservationAmount());
		timestamps.markUpdated(now);
	}

	public void markCancelled(BigDecimal refundAmount, boolean refund, LocalDateTime now) {
		if (refund && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
			billing.recordRefund(refundAmount);
		}
		reservationStatus = ReservationStatus.CANCELLED;
		timestamps.markUpdated(now);
	}

	public boolean matchesQuery(String query) {
		String q = query.trim().toLowerCase();
		return reservationCode.toLowerCase().contains(q)
				|| reservationGuest.getGuestFullName().toLowerCase().contains(q)
				|| reservationGuest.getGuestEmail().toLowerCase().contains(q)
				|| reservationRoom.getRoomNumber().toLowerCase().contains(q);
	}

	@PostLoad
	private void initEmbeddables() {
		if (stay == null) stay = new StayDetails();
		if (extras == null) extras = new ReservationExtras();
		if (billing == null) billing = new ReservationAccountingDetails();
		if (timestamps == null) timestamps = new AuditTimestamps();
	}
}
