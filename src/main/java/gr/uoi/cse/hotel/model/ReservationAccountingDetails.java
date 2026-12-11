package gr.uoi.cse.hotel.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Embeddable
@Getter
@Setter
public class ReservationAccountingDetails {

	@Enumerated(EnumType.STRING)
	private PaymentStatus paymentStatus;

	private BigDecimal roomAmount;
	private BigDecimal extrasCost;
	private BigDecimal discountAmount;
	private BigDecimal totalReservationAmount;
	private BigDecimal totalPaidAmount;

	private String bookingSource;

	@Column(unique = true)
	private String reservationCode;
}
