package gr.uoi.cse.hotel.model;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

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

	public long getNights() {
		return ChronoUnit.DAYS.between(checkInDate, checkOutDate);
	}

	public boolean overlapsDateRange(LocalDate from, LocalDate to) {
		boolean afterFrom = from == null || !checkOutDate.isBefore(from);
		boolean beforeTo = to == null || !checkInDate.isAfter(to);
		return afterFrom && beforeTo;
	}
}
