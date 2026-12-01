package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments")
public class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long paymentId;
	@ManyToOne(optional = false)
	private Reservation targetReservation;

	private BigDecimal amountOwed;
	private String methodOfPayment;
	private String discountCode;
	@Column(updatable = false)
	private LocalDateTime timeOfPayment;
	private boolean isRefund;

	public Payment() {

	}

	public Payment(Reservation targetReservation, BigDecimal amountOwed, String methodOfPayment, String discountCode, boolean isRefund) {
		this.targetReservation = targetReservation;
		this.amountOwed = amountOwed;
		this.methodOfPayment = methodOfPayment;
		this.discountCode = discountCode;
		this.isRefund = isRefund;

	}

	public Long getPaymentId() {
		return paymentId;

	}

	public Reservation getTargetReservation() {
		return targetReservation;

	}

	public BigDecimal getAmountOwed() {
		return amountOwed;

	}

	public String getMethodOfPayment() {
		return methodOfPayment;

	}

	public String getDiscountCode() {
		return discountCode;

	}

	public LocalDateTime getTimeOfPayment() {
		return timeOfPayment;
	}


	@PrePersist
	protected void onCreate() {
		if (this.timeOfPayment == null) {
			this.timeOfPayment = LocalDateTime.now();
		}
	}

	public boolean isRefund() {
		return isRefund;

	}

}
