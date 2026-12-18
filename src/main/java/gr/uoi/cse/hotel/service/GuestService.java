package gr.uoi.cse.hotel.service;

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

	public Guest createGuest(String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendWelcome) {
		validateGuestData(firstName, lastName, email, phone, country, null);

		Guest guest = new Guest();
		guest.updateProfile(firstName, lastName, email, phone, country, documentNumber, vip);
		guest = guests.save(guest);

		auditService.recordEvent(HotelEventType.GUEST, guest.getGuestId(), HotelEventAction.CREATED, actor,
				"email=" + guest.getGuestEmail() + ", vip=" + vip);
		if (sendWelcome) {
			notificationService.sendGuestWelcome(guest);
		}
		return guest;
	}

	public Guest updateGuest(Long id, String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendNotice) {
		Guest guest = getGuest(id);
		validateGuestData(firstName, lastName, email, phone, country, id);

		String changes = guest.getGuestEmail() + "->" + email;
		guest.updateProfile(firstName, lastName, email, phone, country, documentNumber, vip);
		guests.save(guest);

		auditService.recordEvent(HotelEventType.GUEST, id, HotelEventAction.UPDATED, actor, changes);
		if (sendNotice) {
			notificationService.sendGuestProfileUpdated(guest);
		}
		return guest;
	}

	public Guest saveGuest(Guest guest) {
		return guests.save(guest);
	}

	private void validateGuestData(String firstName, String lastName, String email, String phone, String country,
			Long existingGuestId) {
		List<String> errors = new ArrayList<>();
		if (firstName == null || firstName.trim().length() < MIN_NAME_LENGTH) {
			errors.add("First name must contain at least 2 characters");
		}
		if (lastName == null || lastName.trim().length() < MIN_NAME_LENGTH) {
			errors.add("Last name must contain at least 2 characters");
		}
		if (email == null || !email.matches(EMAIL_REGEX)) {
			errors.add("Valid email is required");
		}
		if (isEmailRegisteredToAnotherGuest(email, existingGuestId)) {
			errors.add("Email already registered");
		}
		if (phone != null && !phone.isBlank() && !phone.matches(PHONE_REGEX)) {
			errors.add("Invalid phone");
		}
		if (country == null || country.isBlank()) {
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
