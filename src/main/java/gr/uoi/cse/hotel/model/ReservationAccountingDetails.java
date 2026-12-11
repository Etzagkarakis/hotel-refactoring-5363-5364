package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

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

    public PaymentStatus getPaymentStatus() {
		return paymentStatus;

	}

	public void setPaymentStatus(PaymentStatus v) {
		paymentStatus = v;

	}
    public BigDecimal getRoomAmount() {
		return roomAmount;

	}

	public void setRoomAmount(BigDecimal v) {
		roomAmount = v;

	}

	public BigDecimal getExtrasCost() {
		return extrasCost;

	}

	public void setExtrasCost(BigDecimal v) {
		extrasCost = v;

	}

	public BigDecimal getDiscountAmount() {
		return discountAmount;

	}

	public void setDiscountAmount(BigDecimal v) {
		discountAmount = v;

	}

	public BigDecimal getTotalReservationAmount() {
		return totalReservationAmount;

	}

	public void setTotalReservationAmount(BigDecimal v) {
		totalReservationAmount = v;

	}

	public BigDecimal getTotalPaidAmount() {
		return totalPaidAmount;

	}

	public void setTotalPaidAmount(BigDecimal v) {
		totalPaidAmount = v;

	}

	public String getBookingSource() {
		return bookingSource;

	}

	public void setBookingSource(String v) {
		bookingSource = v;

	}

	public String getReservationCode() {
		return reservationCode;

	}

	public void setReservationCode(String v) {
		reservationCode = v;

	}
}
