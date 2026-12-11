package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "reservations")
@Getter
@Setter
@NoArgsConstructor
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long reservationId;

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

	@PostLoad
	private void initEmbeddables() {
		if (stay == null) stay = new StayDetails();
		if (extras == null) extras = new ReservationExtras();
		if (billing == null) billing = new ReservationAccountingDetails();
		if (timestamps == null) timestamps = new AuditTimestamps();
	}
}