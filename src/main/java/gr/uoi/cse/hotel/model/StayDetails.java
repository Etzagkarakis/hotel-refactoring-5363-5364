package gr.uoi.cse.hotel.model;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Embeddable
@Getter
@Setter
public class StayDetails {

	private LocalDate checkInDate;
	private LocalDate checkOutDate;
	private int adults;
	private int children;

	private LocalDateTime timeGuestCheckedIn;
	private LocalDateTime timeGuestCheckedOut;
}
