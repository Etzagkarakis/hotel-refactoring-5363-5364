package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Validates reservation booking, modification, cancellation, check-in, and check-out
 * inputs and state preconditions.
 * Primary reason to change: reservation validation constraints or state-transition preconditions change.
 */
@Component
public class ReservationValidator {

	private static final int MAX_SPECIAL_REQUESTS_LENGTH = 1000;
	private static final int MIN_CANCELLATION_REASON_LENGTH = 5;
	private static final int MIN_DOCUMENT_NUMBER_LENGTH = 5;

	public void validateCreate(CreateReservationRequest request) {
		List<String> errors = new ArrayList<>();
		if (request.getGuestId() == null) {
			errors.add("Guest is required");
		}
		collectCommonBookingErrors(errors, request.getRoomId(), request.toStayDetails(),
				request.getSpecialRequests(), request.getSource());
		throwIfInvalid(errors);
	}

	public void validateUpdate(Reservation reservation, UpdateReservationRequest request) {
		List<String> errors = new ArrayList<>();
		collectCommonBookingErrors(errors, request.getRoomId(), request.toStayDetails(),
				request.getSpecialRequests(), request.getSource());
		throwIfInvalid(errors);

		if (reservation.getReservationStatus() == ReservationStatus.CHECKED_OUT
				|| reservation.getReservationStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Completed or cancelled reservation cannot be edited");
		}
	}

	public void validateRoomEligibility(Room room, int totalGuests) {
		if (!room.isActive()) {
			throw new IllegalStateException("Inactive room cannot be reserved");
		}
		if (!room.canAccommodate(totalGuests)) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
	}

	public void validateCancellation(Reservation reservation, CancelReservationRequest request) {
		if (reservation.getReservationStatus() == ReservationStatus.CHECKED_IN
				|| reservation.getReservationStatus() == ReservationStatus.CHECKED_OUT) {
			throw new IllegalStateException("Checked-in or completed stay cannot be cancelled");
		}
		if (reservation.getReservationStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Reservation is already cancelled");
		}
		if (request.getReason() == null || request.getReason().trim().length() < MIN_CANCELLATION_REASON_LENGTH) {
			throw new IllegalArgumentException("Cancellation reason must have at least 5 characters");
		}
	}

	public void validateCheckIn(Reservation reservation, CheckInRequest request) {
		if (reservation.getReservationStatus() != ReservationStatus.CONFIRMED) {
			throw new IllegalStateException("Only confirmed reservations can check in");
		}
		if (!LocalDate.now().equals(reservation.getStay().getCheckInDate())) {
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		}
		int totalGuests = request.getActualAdults() + request.getActualChildren();
		if (request.getActualAdults() < 1 || !reservation.getReservationRoom().canAccommodate(totalGuests)) {
			throw new IllegalArgumentException("Invalid guest count");
		}
		if (request.getDocumentNumber() == null
				|| request.getDocumentNumber().trim().length() < MIN_DOCUMENT_NUMBER_LENGTH) {
			throw new IllegalArgumentException("Identity document is required");
		}
		if (!request.isRoomInspected() || !reservation.getReservationRoom().isRoomClean()) {
			throw new IllegalStateException("Room must be inspected and clean");
		}
	}

	public void validateCheckOut(Reservation reservation, CheckOutRequest request) {
		if (reservation.getReservationStatus() != ReservationStatus.CHECKED_IN) {
			throw new IllegalStateException("Only checked-in reservations can check out");
		}
		if (request.getMinibar() == null || request.getMinibar().signum() < 0
				|| request.getDamages() == null || request.getDamages().signum() < 0
				|| request.getLateFee() == null || request.getLateFee().signum() < 0) {
			throw new IllegalArgumentException("Charges cannot be negative");
		}
	}

	private void collectCommonBookingErrors(List<String> errors, Long roomId, StayDetails stay, String specialRequests,
			String source) {
		LocalDate checkIn = stay.getCheckInDate();
		LocalDate checkOut = stay.getCheckOutDate();

		if (roomId == null) {
			errors.add("Room is required");
		}
		if (checkIn == null) {
			errors.add("Check-in date is required");
		}
		if (checkOut == null) {
			errors.add("Check-out date is required");
		}
		if (checkIn != null && checkOut != null && !checkOut.isAfter(checkIn)) {
			errors.add("Check-out must be after check-in");
		}
		if (checkIn != null && checkIn.isBefore(LocalDate.now())) {
			errors.add("Check-in cannot be in the past");
		}
		if (stay.getAdults() < 1) {
			errors.add("At least one adult is required");
		}
		if (stay.getChildren() < 0) {
			errors.add("Children cannot be negative");
		}
		if (specialRequests != null && specialRequests.length() > MAX_SPECIAL_REQUESTS_LENGTH) {
			errors.add("Special requests must not exceed 1000 characters");
		}
		boolean validSource = source != null && Arrays.stream(BookingSource.values())
				.anyMatch(s -> s.name().equals(source));
		if (!validSource) {
			errors.add("A valid source is required");
		}
	}

	private void throwIfInvalid(List<String> errors) {
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}
}
