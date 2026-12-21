package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.PaymentRequest;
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

	public PaymentTransaction recordPayment(Long reservationId, PaymentRequest request) {
		Reservation reservation = reservations.findById(reservationId)
				.orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
		return recordPayment(reservation, request);
	}

	public PaymentTransaction recordPayment(Reservation reservation, PaymentRequest request) {
		PaymentMethod paymentMethod = validateAndParsePayment(request);

		PaymentTransaction transaction = payments.save(PaymentTransaction.payment(
				reservation, request.getAmount(), paymentMethod, request.getReference().trim()));
		reservation.recordPayment(request.getAmount());
		reservations.save(reservation);

		auditService.recordEvent(HotelEventType.PAYMENT, transaction.getId(), HotelEventAction.RECEIVED,
				request.getActor(),
				"reservation=" + reservation.getReservationCode() + ", amount=" + request.getAmount());
		if (request.isSendReceipt()) {
			notificationService.sendPaymentReceipt(reservation, request.getAmount());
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

	private PaymentMethod validateAndParsePayment(PaymentRequest request) {
		if (request.getAmount() == null || request.getAmount().signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		if (request.getMethod() == null || !ACCEPTED_CUSTOMER_METHODS.contains(request.getMethod())) {
			throw new IllegalArgumentException("Invalid payment method");
		}
		if (request.getReference() == null || request.getReference().isBlank()) {
			throw new IllegalArgumentException("Payment reference is required");
		}
		return PaymentMethod.valueOf(request.getMethod());
	}
}
