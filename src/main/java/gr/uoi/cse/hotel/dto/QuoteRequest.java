package gr.uoi.cse.hotel.dto;

import gr.uoi.cse.hotel.model.ReservationExtras;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class QuoteRequest {

	private Long roomId;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate checkIn;

	@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
	private LocalDate checkOut;

	private int adults = 1;
	private int children = 0;
	private boolean breakfast;
	private boolean parking;
	private boolean transfer;
	private String promoCode;
	private boolean vip;

	public ReservationExtras toExtras() {
		return new ReservationExtras(breakfast, parking, transfer, null);
	}
}
