package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

@Service
@Transactional
public class HotelManager {

	private final RoomRepository rooms;
	private final GuestRepository guests;
	private final ReservationRepository reservations;
	private final PaymentRepository payments;
	private final EventRepository events;
	private final List<String> outbox = new CopyOnWriteArrayList<>();

	public HotelManager(RoomRepository rooms, GuestRepository guests, ReservationRepository reservations,
			PaymentRepository payments, EventRepository events) {
		this.rooms = rooms;
		this.guests = guests;
		this.reservations = reservations;
		this.payments = payments;
		this.events = events;
	}

	public List<Reservation> searchReservations(String query, String status, LocalDate from, LocalDate to,
			String source, boolean unpaidOnly) {

		ReservationStatus statusFilter = (status != null && !status.isBlank() && !"ALL".equals(status))
				? ReservationStatus.valueOf(status)
				: null;
		BookingSource sourceFilter = (source != null && !source.isBlank() && !"ALL".equals(source))
				? BookingSource.valueOf(source.toUpperCase())
				: null;

		return reservations.findAllByOrderByStayCheckInDateDesc().stream()
				.filter(r -> query == null || query.isBlank() || r.matchesQuery(query))
				.filter(r -> statusFilter == null || r.getReservationStatus() == statusFilter)
				.filter(r -> r.getStay().overlapsDateRange(from, to))
				.filter(r -> sourceFilter == null || r.getBookingSource() == sourceFilter)
				.filter(r -> !unpaidOnly || (r.getBilling().getPaymentStatus() != PaymentStatus.PAID
						&& r.getReservationStatus() != ReservationStatus.CANCELLED))
				.toList();
	}

	public BigDecimal quoteReservation(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean transfer, String promoCode, boolean vip) {

		if (roomId == null) {
			throw new IllegalArgumentException("Room is required");
		}
		if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
			throw new IllegalArgumentException("Check-out must be after check-in");
		}

		Room room = rooms.findById(roomId).orElseThrow(() -> new IllegalArgumentException("Room not found"));
		if (adults < 1 || !room.canAccommodate(adults + children)) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}

		ReservationExtras extras = new ReservationExtras(breakfast, parking, transfer, null);
		return calculatePrice(room, checkIn, checkOut, adults, children, extras, promoCode, vip).totalAmount();
	}

	public Reservation createReservation(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, BigDecimal deposit, String paymentMethod, String actor,
			boolean sendConfirmation) {

		List<String> errors = new ArrayList<>();
		if (guestId == null) {
			errors.add("Guest is required");
		}
		collectReservationErrors(errors, roomId, checkIn, checkOut, adults, children, specialRequests, source);
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}

		Guest guest = getGuest(guestId);
		Room room = rooms.findById(roomId).orElseThrow(() -> new IllegalArgumentException("Room not found"));

		if (!room.isActive()) {
			throw new IllegalStateException("Inactive room cannot be reserved");
		}
		if (!room.canAccommodate(adults + children)) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
		if (!reservations.overlapping(roomId, checkIn, checkOut).isEmpty()) {
			throw new IllegalStateException("Room is not available for these dates");
		}

		ReservationExtras extras = new ReservationExtras(breakfast, parking, airportTransfer, clean(specialRequests));
		PriceBreakdown pricing = calculatePrice(room, checkIn, checkOut, adults, children, extras, promoCode,
				guest.isVipStatus());

		LocalDateTime now = LocalDateTime.now();
		boolean hasDeposit = deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0;

		Reservation r = new Reservation();
		r.setReservationCode(
				"RSV-" + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + (reservations.count() + 1));
		r.setReservationGuest(guest);
		r.setReservationRoom(room);
		r.setBookingSource(BookingSource.valueOf(source));
		r.getStay().setCheckInDate(checkIn);
		r.getStay().setCheckOutDate(checkOut);
		r.getStay().setAdults(adults);
		r.getStay().setChildren(children);
		r.setExtras(extras);
		r.getBilling().initializeForNewReservation(pricing);
		r.setReservationStatus(hasDeposit ? ReservationStatus.CONFIRMED : ReservationStatus.PENDING);
		r.getTimestamps().initialize(now);
		r = reservations.save(r);

		if (hasDeposit) {
			recordPaymentInternal(r, deposit, paymentMethod, "DEPOSIT-" + r.getReservationCode(), actor);
		}

		events.save(new HotelEvent(HotelEventType.RESERVATION, r.getReservationId(), HotelEventAction.CREATED, actor,
				"room=" + room.getRoomNumber() + ", total=" + pricing.totalAmount()));

		if (sendConfirmation) {
			outbox.add("TO=" + guest.getGuestEmail() + "|SUBJECT=Reservation " + r.getReservationCode() + "|BODY=Stay "
					+ checkIn + " to " + checkOut + ", total EUR " + pricing.totalAmount());
		}

		return r;
	}

	public Reservation updateReservation(Long id, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, String actor, boolean notifyGuest) {

		Reservation r = getReservation(id);
		List<String> errors = new ArrayList<>();
		collectReservationErrors(errors, roomId, checkIn, checkOut, adults, children, specialRequests, source);
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
		if (r.getReservationStatus() == ReservationStatus.CHECKED_OUT
				|| r.getReservationStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Completed or cancelled reservation cannot be edited");
		}

		Room room = rooms.findById(roomId).orElseThrow(() -> new IllegalArgumentException("Room not found"));
		if (!room.isActive()) {
			throw new IllegalStateException("Inactive room cannot be reserved");
		}
		if (!room.canAccommodate(adults + children)) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
		if (reservations.overlapping(roomId, checkIn, checkOut).stream()
				.anyMatch(x -> !x.getReservationId().equals(id))) {
			throw new IllegalStateException("Room is not available for these dates");
		}

		ReservationExtras extras = new ReservationExtras(breakfast, parking, airportTransfer, clean(specialRequests));
		PriceBreakdown pricing = calculatePrice(room, checkIn, checkOut, adults, children, extras, promoCode,
				r.getReservationGuest().isVipStatus());

		String changes = "room=" + r.getReservationRoom().getRoomNumber() + "->" + room.getRoomNumber() + ", dates="
				+ r.getStay().getCheckInDate() + "/" + r.getStay().getCheckOutDate() + "->" + checkIn + "/" + checkOut
				+ ", total=" + r.getBilling().getTotalReservationAmount() + "->" + pricing.totalAmount();

		r.setReservationRoom(room);
		r.setBookingSource(BookingSource.valueOf(source));
		r.getStay().setCheckInDate(checkIn);
		r.getStay().setCheckOutDate(checkOut);
		r.getStay().setAdults(adults);
		r.getStay().setChildren(children);
		r.setExtras(extras);
		r.getBilling().applyPricing(pricing);
		r.getTimestamps().markUpdated(LocalDateTime.now());
		reservations.save(r);

		events.save(new HotelEvent(HotelEventType.RESERVATION, id, HotelEventAction.UPDATED, actor, changes));
		if (notifyGuest) {
			outbox.add("TO=" + r.getReservationGuest().getGuestEmail() + "|SUBJECT=Reservation updated|BODY=" + changes);
		}
		return r;
	}

	public Reservation cancelReservation(Long id, String reason, boolean waiveFee, boolean refund, String actor,
			boolean notifyGuest) {

		Reservation r = getReservation(id);
		if (r.getReservationStatus() == ReservationStatus.CHECKED_IN
				|| r.getReservationStatus() == ReservationStatus.CHECKED_OUT) {
			throw new IllegalStateException("Checked-in or completed stay cannot be cancelled");
		}
		if (r.getReservationStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Reservation is already cancelled");
		}
		if (reason == null || reason.trim().length() < 5) {
			throw new IllegalArgumentException("Cancellation reason must have at least 5 characters");
		}

		BigDecimal fee = BigDecimal.ZERO;
		long days = ChronoUnit.DAYS.between(LocalDate.now(), r.getStay().getCheckInDate());
		if (!waiveFee) {
			if (days < 1) {
				fee = r.getBilling().getTotalReservationAmount();
			} else if (days < 3) {
				fee = r.getBilling().getTotalReservationAmount().multiply(new BigDecimal("0.50"));
			} else if (days < 7) {
				fee = r.getBilling().getRoomAmount().divide(
						BigDecimal.valueOf(Math.max(1, r.getStay().getNights())), 2, RoundingMode.HALF_UP);
			}
		}

		BigDecimal refundAmount = r.getBilling().calculateRefundableAmount(fee);
		if (refund && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
			payments.save(PaymentTransaction.refund(r, refundAmount, "CANCEL-" + r.getReservationCode()));
		}

		r.markCancelled(refundAmount, refund, LocalDateTime.now());
		reservations.save(r);
		events.save(new HotelEvent(HotelEventType.RESERVATION, id, HotelEventAction.CANCELLED, actor,
				"reason=" + reason.trim() + ", fee=" + fee + ", refund=" + refundAmount));
		if (notifyGuest) {
			outbox.add("TO=" + r.getReservationGuest().getGuestEmail()
					+ "|SUBJECT=Reservation cancelled|BODY=Cancellation fee EUR " + fee + ", refund EUR " + refundAmount);
		}
		return r;
	}

	public Reservation checkIn(Long id, int actualAdults, int actualChildren, String documentNumber,
			boolean roomInspected, String notes, String actor, boolean sendWelcome) {

		Reservation r = getReservation(id);
		if (r.getReservationStatus() != ReservationStatus.CONFIRMED) {
			throw new IllegalStateException("Only confirmed reservations can check in");
		}
		if (!LocalDate.now().equals(r.getStay().getCheckInDate())) {
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		}
		if (actualAdults < 1 || !r.getReservationRoom().canAccommodate(actualAdults + actualChildren)) {
			throw new IllegalArgumentException("Invalid guest count");
		}
		if (documentNumber == null || documentNumber.trim().length() < 5) {
			throw new IllegalArgumentException("Identity document is required");
		}
		if (!roomInspected || !r.getReservationRoom().isRoomClean()) {
			throw new IllegalStateException("Room must be inspected and clean");
		}

		r.markCheckedIn(actualAdults, actualChildren, documentNumber, LocalDateTime.now());
		reservations.save(r);
		guests.save(r.getReservationGuest());
		rooms.save(r.getReservationRoom());
		events.save(new HotelEvent(HotelEventType.RESERVATION, id, HotelEventAction.CHECKED_IN, actor,
				"guests=" + (actualAdults + actualChildren) + ", notes=" + clean(notes)));
		if (sendWelcome) {
			outbox.add("TO=" + r.getReservationGuest().getGuestEmail()
					+ "|SUBJECT=Welcome|BODY=Welcome to our hotel. Room " + r.getReservationRoom().getRoomNumber());
		}
		return r;
	}

	public Reservation checkOut(Long id, BigDecimal minibar, BigDecimal damages, BigDecimal lateFee,
			String paymentMethod, String paymentReference, String actor, boolean emailInvoice) {

		Reservation r = getReservation(id);
		if (r.getReservationStatus() != ReservationStatus.CHECKED_IN) {
			throw new IllegalStateException("Only checked-in reservations can check out");
		}
		if (minibar == null || minibar.signum() < 0 || damages == null || damages.signum() < 0 || lateFee == null
				|| lateFee.signum() < 0) {
			throw new IllegalArgumentException("Charges cannot be negative");
		}

		BigDecimal charges = minibar.add(damages).add(lateFee);
		r.getBilling().addCharges(charges);
		BigDecimal balance = r.getBilling().getRemainingBalance();
		if (balance.signum() > 0) {
			recordPaymentInternal(r, balance, paymentMethod, paymentReference, actor);
		}

		r.markCheckedOut(LocalDateTime.now());
		reservations.save(r);
		rooms.save(r.getReservationRoom());
		guests.save(r.getReservationGuest());
		events.save(new HotelEvent(HotelEventType.RESERVATION, id, HotelEventAction.CHECKED_OUT, actor,
				"extra charges=" + charges + ", total=" + r.getBilling().getTotalReservationAmount()));
		if (emailInvoice) {
			outbox.add("TO=" + r.getReservationGuest().getGuestEmail() + "|SUBJECT=Invoice " + r.getReservationCode()
					+ "|BODY=Total EUR " + r.getBilling().getTotalReservationAmount() + ", paid EUR "
					+ r.getBilling().getTotalPaidAmount());
		}
		return r;
	}

	public PaymentTransaction recordPayment(Long id, BigDecimal amount, String method, String reference, String actor,
			boolean sendReceipt) {
		Reservation r = getReservation(id);
		PaymentTransaction p = recordPaymentInternal(r, amount, method, reference, actor);
		if (sendReceipt) {
			outbox.add("TO=" + r.getReservationGuest().getGuestEmail() + "|SUBJECT=Payment receipt|BODY=Received EUR "
					+ amount + " for " + r.getReservationCode());
		}
		return p;
	}

	private PaymentTransaction recordPaymentInternal(Reservation r, BigDecimal amount, String method, String reference,
			String actor) {
		if (amount == null || amount.signum() <= 0) {
			throw new IllegalArgumentException("Payment amount must be positive");
		}
		if (method == null || !List.of("CASH", "CARD", "BANK_TRANSFER").contains(method)) {
			throw new IllegalArgumentException("Invalid payment method");
		}
		if (reference == null || reference.isBlank()) {
			throw new IllegalArgumentException("Payment reference is required");
		}

		PaymentTransaction p = payments.save(
				PaymentTransaction.payment(r, amount, PaymentMethod.valueOf(method), reference.trim()));
		r.recordPayment(amount);
		reservations.save(r);
		events.save(new HotelEvent(HotelEventType.PAYMENT, p.getId(), HotelEventAction.RECEIVED, actor,
				"reservation=" + r.getReservationCode() + ", amount=" + amount));
		return p;
	}

	public Guest createGuest(String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendWelcome) {
		validateGuestInput(firstName, lastName, email, phone, country, null);

		Guest g = new Guest();
		g.updateProfile(firstName, lastName, email, phone, country, documentNumber, vip);
		g = guests.save(g);

		events.save(new HotelEvent(HotelEventType.GUEST, g.getGuestId(), HotelEventAction.CREATED, actor,
				"email=" + g.getGuestEmail() + ", vip=" + vip));
		if (sendWelcome) {
			outbox.add("TO=" + g.getGuestEmail() + "|SUBJECT=Welcome|BODY=Welcome " + g.getGuestFirstName());
		}
		return g;
	}

	public Guest updateGuest(Long id, String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendNotice) {
		Guest g = getGuest(id);
		validateGuestInput(firstName, lastName, email, phone, country, id);

		String changes = g.getGuestEmail() + "->" + email;
		g.updateProfile(firstName, lastName, email, phone, country, documentNumber, vip);
		guests.save(g);

		events.save(new HotelEvent(HotelEventType.GUEST, id, HotelEventAction.UPDATED, actor, changes));
		if (sendNotice) {
			outbox.add("TO=" + g.getGuestEmail() + "|SUBJECT=Profile updated|BODY=Your guest profile was updated");
		}
		return g;
	}

	public String managementReport(LocalDate from, LocalDate to, boolean includeCancelled, boolean details,
			String format) {
		if (from == null || to == null || to.isBefore(from)) {
			throw new IllegalArgumentException("Invalid report dates");
		}

		ReportFormat reportFormat = "CSV".equalsIgnoreCase(format) ? ReportFormat.CSV : ReportFormat.TEXT;
		List<Reservation> list = reservations.findAllByOrderByStayCheckInDateDesc().stream()
				.filter(r -> !r.getStay().getCheckInDate().isBefore(from) && !r.getStay().getCheckInDate().isAfter(to))
				.filter(r -> includeCancelled || r.getReservationStatus() != ReservationStatus.CANCELLED)
				.toList();

		BigDecimal revenue = list.stream()
				.filter(r -> r.getReservationStatus() != ReservationStatus.CANCELLED)
				.map(r -> r.getBilling().getTotalReservationAmount())
				.reduce(BigDecimal.ZERO, BigDecimal::add);

		long nights = list.stream().mapToLong(r -> r.getStay().getNights()).sum();

		StringBuilder b = new StringBuilder();
		if (reportFormat == ReportFormat.CSV) {
			b.append("code,guest,room,arrival,status,total\n");
			for (Reservation r : list) {
				b.append(r.getReservationCode()).append(',')
						.append(r.getReservationGuest().getGuestFullName()).append(',')
						.append(r.getReservationRoom().getRoomNumber()).append(',')
						.append(r.getStay().getCheckInDate()).append(',')
						.append(r.getReservationStatus()).append(',')
						.append(r.getBilling().getTotalReservationAmount()).append('\n');
			}
		} else {
			b.append("HOTEL MANAGEMENT REPORT\nPeriod: ").append(from).append(" - ").append(to)
					.append("\nReservations: ").append(list.size())
					.append("\nRoom nights: ").append(nights)
					.append("\nRevenue: EUR ").append(revenue).append('\n');
			if (details) {
				for (Reservation r : list) {
					b.append(r.getReservationCode()).append(" | ")
							.append(r.getReservationGuest().getGuestFullName()).append(" | room ")
							.append(r.getReservationRoom().getRoomNumber()).append(" | ")
							.append(r.getReservationStatus()).append(" | EUR ")
							.append(r.getBilling().getTotalReservationAmount()).append('\n');
				}
			}
		}

		events.save(new HotelEvent(HotelEventType.REPORT, null, HotelEventAction.GENERATED, "manager",
				"period=" + from + "/" + to + ", rows=" + list.size()));
		return b.toString();
	}

	public void markRoomClean(Long id, boolean inspected, String employee) {
		Room r = rooms.findById(id).orElseThrow(() -> new IllegalArgumentException("Room not found"));
		if (!inspected) {
			throw new IllegalArgumentException("Room inspection is required");
		}
		r.markClean();
		rooms.save(r);
		events.save(new HotelEvent(HotelEventType.ROOM, id, HotelEventAction.CLEANED, employee,
				"room=" + r.getRoomNumber()));
	}

	public Reservation getReservation(Long id) {
		return reservations.findById(id).orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}

	public Guest getGuest(Long id) {
		return guests.findById(id).orElseThrow(() -> new IllegalArgumentException("Guest not found"));
	}

	public List<Room> allRooms() {
		return rooms.findAll();
	}

	public List<Room> activeRooms() {
		return rooms.findByActiveTrueOrderByRoomNumber();
	}

	public List<Guest> allGuests() {
		return guests.findAllByOrderByGuestLastNameAscGuestFirstNameAsc();
	}

	public List<Reservation> allReservations() {
		return reservations.findAllByOrderByStayCheckInDateDesc();
	}

	public List<PaymentTransaction> payments(Long id) {
		return payments.findByReservationReservationIdOrderByPaidAt(id);
	}

	public List<HotelEvent> events() {
		return events.findTop100ByOrderByOccurredAtDesc();
	}

	public List<String> outbox() {
		return List.copyOf(outbox);
	}

	public void clearOutbox() {
		outbox.clear();
	}

	private PriceBreakdown calculatePrice(Room room, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			ReservationExtras extras, String promoCode, boolean vip) {
		long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
		BigDecimal roomAmount = BigDecimal.ZERO;

		for (int i = 0; i < nights; i++) {
			LocalDate day = checkIn.plusDays(i);
			BigDecimal rate = room.getRoomBasePrice();
			int month = day.getMonthValue();
			if (month == 7 || month == 8) {
				rate = rate.multiply(new BigDecimal("1.40"));
			} else if (month == 6 || month == 9) {
				rate = rate.multiply(new BigDecimal("1.20"));
			}
			if (day.getDayOfWeek() == DayOfWeek.FRIDAY || day.getDayOfWeek() == DayOfWeek.SATURDAY) {
				rate = rate.multiply(new BigDecimal("1.15"));
			}
			roomAmount = roomAmount.add(rate);
		}

		BigDecimal extrasCost = BigDecimal.ZERO;
		if (extras.isIncludesBreakfast()) {
			extrasCost = extrasCost.add(BigDecimal.valueOf(12L * (adults + children) * nights));
		}
		if (extras.isIncludesParking()) {
			extrasCost = extrasCost.add(BigDecimal.valueOf(8L * nights));
		}
		if (extras.isIncludesAirportTransfer()) {
			extrasCost = extrasCost.add(new BigDecimal("45"));
		}

		BigDecimal subtotal = roomAmount.add(extrasCost);
		BigDecimal discount = BigDecimal.ZERO;
		if (vip) {
			discount = discount.add(subtotal.multiply(new BigDecimal("0.10")));
		}
		if ("SUMMER10".equalsIgnoreCase(promoCode)) {
			discount = discount.add(roomAmount.multiply(new BigDecimal("0.10")));
		}
		if (nights >= 7) {
			discount = discount.add(roomAmount.multiply(new BigDecimal("0.07")));
		}

		return PriceBreakdown.of(roomAmount, extrasCost, discount);
	}

	private void collectReservationErrors(List<String> errors, Long roomId, LocalDate checkIn, LocalDate checkOut,
			int adults, int children, String specialRequests, String source) {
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
		if (adults < 1) {
			errors.add("At least one adult is required");
		}
		if (children < 0) {
			errors.add("Children cannot be negative");
		}
		if (specialRequests != null && specialRequests.length() > 1000) {
			errors.add("Special requests must not exceed 1000 characters");
		}
		boolean validSource = source != null && Arrays.stream(BookingSource.values())
				.anyMatch(s -> s.name().equals(source));
		if (!validSource) {
			errors.add("A valid source is required");
		}
	}

	private void validateGuestInput(String firstName, String lastName, String email, String phone, String country,
			Long existingGuestId) {
		List<String> errors = new ArrayList<>();
		if (firstName == null || firstName.trim().length() < 2) {
			errors.add("First name must contain at least 2 characters");
		}
		if (lastName == null || lastName.trim().length() < 2) {
			errors.add("Last name must contain at least 2 characters");
		}
		if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
			errors.add("Valid email is required");
		}
		Optional<Guest> existing = email == null ? Optional.empty() : guests.findByGuestEmailIgnoreCase(email.trim());
		if (existing.isPresent() && !Objects.equals(existing.get().getGuestId(), existingGuestId)) {
			errors.add("Email already registered");
		}
		if (phone != null && !phone.isBlank() && !phone.matches("[+0-9 ()-]{7,25}")) {
			errors.add("Invalid phone");
		}
		if (country == null || country.isBlank()) {
			errors.add("Country is required");
		}
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}

	private String clean(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
