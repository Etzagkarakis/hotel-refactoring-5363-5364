package gr.uoi.cse.hotel.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PaymentRequest {

	private BigDecimal amount;
	private String method;
	private String reference;
	private String actor = "reception";
	private boolean sendReceipt = true;
}
