package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.PaymentRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * Processes reservation payments, refunds, and payment history lookups.
 * Primary reason to change: accepted payment methods, payment validation rules, or refund workflows change.
 */
@Service
@Transactional
public class PaymentService {

	private static final List<String> ACCEPTED_CUSTOMER_METHODS = List.of("CASH", "CARD", "BANK_TRANSFER");

	private final PaymentRepository payments;
	private final ReservationRepository reservations;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public PaymentService(PaymentRepository payments, ReservationRepository reservations, AuditService auditService,
			NotificationService notificationService) {
		this.payments = payments;
		this.reservations = reservations;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public PaymentTransaction recordPayment(Reservation reservation, BigDecimal amount, String method, String reference,
			String actor, boolean sendReceipt) {
		PaymentMethod paymentMethod = validateAndParsePayment(amount, method, reference);

		PaymentTransaction transaction = payments.save(
				PaymentTransaction.payment(reservation, amount, paymentMethod, reference.trim()));
		reservation.recordPayment(amount);
		reservations.save(reservation);

		auditService.recordEvent(HotelEventType.PAYMENT, transaction.getId(), HotelEventAction.RECEIVED, actor,
				"reservation=" + reservation.getReservationCode() + ", amount=" + amount);
		if (sendReceipt) {
			notificationService.sendPaymentReceipt(reservation, amount);
		}
		return transaction;
	}

	public PaymentTransaction recordRefund(Reservation reservation, BigDecimal refundAmount, String reference) {
		return payments.save(PaymentTransaction.refund(reservation, refundAmount, reference));
	}

	@Transactional(readOnly = true)
	public List<PaymentTransaction> getPaymentsForReservation(Long reservationId) {
		return payments.findByReservationReservationIdOrderByPaidAt(reservationId);
	}

	private PaymentMethod validateAndParsePayment(BigDecimal amount, String method, String reference) {
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		if (method == null || !ACCEPTED_CUSTOMER_METHODS.contains(method)) {
			throw new IllegalArgumentException("Invalid payment method");
		}
		if (reference == null || reference.isBlank()) {
			throw new IllegalArgumentException("Payment reference is required");
		}
		return PaymentMethod.valueOf(method);
	}
}
