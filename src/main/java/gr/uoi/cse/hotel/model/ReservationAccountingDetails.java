package gr.uoi.cse.hotel.model;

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

	public void initializeForNewReservation(PriceBreakdown pricing) {
		applyPricing(pricing);
		this.totalPaidAmount = BigDecimal.ZERO;
		this.paymentStatus = PaymentStatus.UNPAID;
	}

	public void applyPricing(PriceBreakdown pricing) {
		this.roomAmount = pricing.roomAmount();
		this.extrasCost = pricing.extrasCost();
		this.discountAmount = pricing.discountAmount();
		this.totalReservationAmount = pricing.totalAmount();
	}

	public void recordPayment(BigDecimal amount) {
		this.totalPaidAmount = this.totalPaidAmount.add(amount);
		this.paymentStatus = this.totalPaidAmount.compareTo(this.totalReservationAmount) >= 0
				? PaymentStatus.PAID
				: PaymentStatus.PARTIALLY_PAID;
	}

	public BigDecimal calculateRefundableAmount(BigDecimal fee) {
		return this.totalPaidAmount.subtract(fee).max(BigDecimal.ZERO);
	}

	public void recordRefund(BigDecimal refundAmount) {
		this.totalPaidAmount = this.totalPaidAmount.subtract(refundAmount);
		this.paymentStatus = PaymentStatus.REFUNDED;
	}

	public void addCharges(BigDecimal charges) {
		this.totalReservationAmount = this.totalReservationAmount.add(charges);
	}

	public BigDecimal getRemainingBalance() {
		return this.totalReservationAmount.subtract(this.totalPaidAmount);
	}
}
