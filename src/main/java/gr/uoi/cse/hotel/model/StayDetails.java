package gr.uoi.cse.hotel.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class StayDetails {
    private LocalDate checkInDate;
	private LocalDate checkOutDate;
	private int adults;
	private int children;

    private LocalDateTime timeGuestCheckedIn;
	private LocalDateTime timeGuestCheckedOut;

    public LocalDate getCheckInDate() {
		return checkInDate;

	}

	public void setCheckInDate(LocalDate v) {
		checkInDate = v;

	}

	public LocalDate getCheckOutDate() {
		return checkOutDate;

	}

	public void setCheckOutDate(LocalDate v) {
		checkOutDate = v;

	}

	public int getAdults() {
		return adults;

	}

	public void setAdults(int v) {
		adults = v;

	}

	public int getChildren() {
		return children;

	}

	public void setChildren(int v) {
		children = v;

	}

    public LocalDateTime getTimeGuestCheckedIn() {
		return timeGuestCheckedIn;

	}

	public void setTimeGuestCheckedIn(LocalDateTime v) {
		timeGuestCheckedIn = v;

	}

	public LocalDateTime getTimeGuestCheckedOut() {
		return timeGuestCheckedOut;

	}

	public void setTimeGuestCheckedOut(LocalDateTime v) {
		timeGuestCheckedOut = v;

	}
}
