package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentTransaction {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(optional = false)
	private Reservation reservation;

	private BigDecimal amount;

	@Enumerated(EnumType.STRING)
	private PaymentMethod method;

	@Enumerated(EnumType.STRING)
	private TransactionType type;

	private String reference;

	@Column(updatable = false)
	private LocalDateTime paidAt;

	private PaymentTransaction(Reservation reservation, BigDecimal amount, PaymentMethod method,
			TransactionType type, String reference) {
		this.reservation = reservation;
		this.amount = amount;
		this.method = method;
		this.type = type;
		this.reference = reference;
	}

	public static PaymentTransaction payment(Reservation reservation, BigDecimal amount, PaymentMethod method,
			String reference) {
		return new PaymentTransaction(reservation, amount, method, TransactionType.PAYMENT, reference);
	}

	public static PaymentTransaction refund(Reservation reservation, BigDecimal amount, String reference) {
		return new PaymentTransaction(reservation, amount.negate(), PaymentMethod.REFUND, TransactionType.REFUND,
				reference);
	}

	@PrePersist
	protected void onCreate() {
		if (this.paidAt == null) {
			this.paidAt = LocalDateTime.now();
		}
	}
}
