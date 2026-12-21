package gr.uoi.cse.hotel.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CheckInRequest {

	private int actualAdults;
	private int actualChildren;
	private String documentNumber;
	private boolean roomInspected;
	private String notes;
	private String actor = "reception";
	private boolean sendWelcome = true;
}
