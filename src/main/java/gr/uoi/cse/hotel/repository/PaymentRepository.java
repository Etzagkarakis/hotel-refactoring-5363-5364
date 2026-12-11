package gr.uoi.cse.hotel.repository;

import gr.uoi.cse.hotel.model.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PaymentRepository extends JpaRepository<PaymentTransaction, Long> {
	List<PaymentTransaction> findByReservationReservationIdOrderByPaidAt(Long id);
}
