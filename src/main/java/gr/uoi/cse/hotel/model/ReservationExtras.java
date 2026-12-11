package gr.uoi.cse.hotel.model;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

@Embeddable
@Getter
@Setter
public class ReservationExtras {
	private boolean includesBreakfast;
	private boolean includesParking;
	private boolean includesAirportTransfer;
	private String specialRequests;
}
