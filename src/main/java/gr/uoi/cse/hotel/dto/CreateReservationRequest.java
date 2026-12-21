package gr.uoi.cse.hotel.dto;

import gr.uoi.cse.hotel.model.ReservationExtras;
import gr.uoi.cse.hotel.model.StayDetails;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateReservationRequest {

	private Long guestId;
	private Long roomId;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate checkIn;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate checkOut;

	private int adults;
	private int children;
	private boolean breakfast;
	private boolean parking;
	private boolean airportTransfer;
	private String specialRequests;
	private String source;
	private String promoCode;
	private BigDecimal deposit = BigDecimal.ZERO;
	private String paymentMethod = "CARD";
	private String actor = "reception";
	private boolean sendConfirmation = true;

	public StayDetails toStayDetails() {
		StayDetails stay = new StayDetails();
		stay.setCheckInDate(checkIn);
		stay.setCheckOutDate(checkOut);
		stay.setAdults(adults);
		stay.setChildren(children);
		return stay;
	}

	public ReservationExtras toExtras() {
		String cleaned = (specialRequests == null || specialRequests.isBlank()) ? null : specialRequests.trim();
		return new ReservationExtras(breakfast, parking, airportTransfer, cleaned);
	}
}
