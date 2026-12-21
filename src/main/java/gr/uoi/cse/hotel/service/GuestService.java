package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEventAction;
import gr.uoi.cse.hotel.model.HotelEventType;
import gr.uoi.cse.hotel.repository.GuestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Manages guest registration, profile updates, validation, and directory queries.
 * Primary reason to change: guest profile fields, contact/identity validation rules, or guest registration rules change.
 */
@Service
@Transactional
public class GuestService {

	private static final int MIN_NAME_LENGTH = 2;
	private static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";
	private static final String PHONE_REGEX = "[+0-9 ()-]{7,25}";

	private final GuestRepository guests;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public GuestService(GuestRepository guests, AuditService auditService, NotificationService notificationService) {
		this.guests = guests;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	@Transactional(readOnly = true)
	public Guest getGuest(Long id) {
		return guests.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("Guest not found"));
	}

	@Transactional(readOnly = true)
	public List<Guest> allGuests() {
		return guests.findAllByOrderByGuestLastNameAscGuestFirstNameAsc();
	}

	public Guest createGuest(GuestRequest request) {
		validateGuestData(request, null);

		Guest guest = new Guest();
		applyRequestToGuest(guest, request);
		guest = guests.save(guest);

		auditService.recordEvent(HotelEventType.GUEST, guest.getGuestId(), HotelEventAction.CREATED,
				request.getActor(), "email=" + guest.getGuestEmail() + ", vip=" + request.isVip());
		if (request.isSendNotification()) {
			notificationService.sendGuestWelcome(guest);
		}
		return guest;
	}

	public Guest updateGuest(Long id, GuestRequest request) {
		Guest guest = getGuest(id);
		validateGuestData(request, id);

		String changes = guest.getGuestEmail() + "->" + request.getEmail();
		applyRequestToGuest(guest, request);
		guests.save(guest);

		auditService.recordEvent(HotelEventType.GUEST, id, HotelEventAction.UPDATED, request.getActor(), changes);
		if (request.isSendNotification()) {
			notificationService.sendGuestProfileUpdated(guest);
		}
		return guest;
	}

	public Guest saveGuest(Guest guest) {
		return guests.save(guest);
	}

	private void applyRequestToGuest(Guest guest, GuestRequest request) {
		guest.updateProfile(
				request.getFirstName(),
				request.getLastName(),
				request.getEmail(),
				request.getPhone(),
				request.getCountry(),
				request.getDocumentNumber(),
				request.isVip());
	}

	private void validateGuestData(GuestRequest request, Long existingGuestId) {
		List<String> errors = new ArrayList<>();
		if (request.getFirstName() == null || request.getFirstName().trim().length() < MIN_NAME_LENGTH) {
			errors.add("First name must contain at least 2 characters");
		}
		if (request.getLastName() == null || request.getLastName().trim().length() < MIN_NAME_LENGTH) {
			errors.add("Last name must contain at least 2 characters");
		}
		if (request.getEmail() == null || !request.getEmail().matches(EMAIL_REGEX)) {
			errors.add("Valid email is required");
		}
		if (isEmailRegisteredToAnotherGuest(request.getEmail(), existingGuestId)) {
			errors.add("Email already registered");
		}
		if (request.getPhone() != null && !request.getPhone().isBlank() && !request.getPhone().matches(PHONE_REGEX)) {
			errors.add("Invalid phone");
		}
		if (request.getCountry() == null || request.getCountry().isBlank()) {
			errors.add("Country is required");
		}
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}

	private boolean isEmailRegisteredToAnotherGuest(String email, Long existingGuestId) {
		if (email == null) {
			return false;
		}
		Optional<Guest> match = guests.findByGuestEmailIgnoreCase(email.trim());
		return match.isPresent() && !Objects.equals(match.get().getGuestId(), existingGuestId);
	}
}
