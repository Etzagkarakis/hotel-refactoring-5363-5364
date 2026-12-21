package gr.uoi.cse.hotel.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CancelReservationRequest {

	private String reason;
	private boolean waiveFee;
	private boolean refund;
	private String actor = "reception";
	private boolean notifyGuest = true;
}
