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
public class CheckOutRequest {

	private BigDecimal minibar = BigDecimal.ZERO;
	private BigDecimal damages = BigDecimal.ZERO;
	private BigDecimal lateFee = BigDecimal.ZERO;
	private String paymentMethod = "CARD";
	private String paymentReference;
	private String actor = "reception";
	private boolean emailInvoice = true;
}
