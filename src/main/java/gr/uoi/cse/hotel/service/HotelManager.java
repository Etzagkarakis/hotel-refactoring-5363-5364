package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Service
@Transactional
public class HotelManager {

	private static final int MAX_SPECIAL_REQUESTS_LENGTH = 1000;
	private static final int MIN_CANCELLATION_REASON_LENGTH = 5;
	private static final int MIN_DOCUMENT_NUMBER_LENGTH = 5;

	private final ReservationRepository reservations;
	private final RoomService roomService;
	private final GuestService guestService;
	private final PricingService pricingService;
	private final PaymentService paymentService;
	private final ReportService reportService;
	private final AuditService auditService;
	private final NotificationService notificationService;

	@Autowired
	public HotelManager(ReservationRepository reservations, RoomService roomService, GuestService guestService,
			PricingService pricingService, PaymentService paymentService, ReportService reportService,
			AuditService auditService, NotificationService notificationService) {
		this.reservations = reservations;
		this.roomService = roomService;
		this.guestService = guestService;
		this.pricingService = pricingService;
		this.paymentService = paymentService;
		this.reportService = reportService;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	public HotelManager(RoomRepository rooms, GuestRepository guests, ReservationRepository reservations,
			PaymentRepository payments, EventRepository events) {
		this.reservations = reservations;
		this.auditService = new AuditService(events);
		this.notificationService = new NotificationService();
		this.pricingService = new PricingService();
		this.roomService = new RoomService(rooms, this.auditService);
		this.guestService = new GuestService(guests, this.auditService, this.notificationService);
		this.paymentService = new PaymentService(payments, reservations, this.auditService, this.notificationService);
		this.reportService = new ReportService(reservations, this.auditService);
	}

	@Transactional(readOnly = true)
	public List<Reservation> searchReservations(String query, String status, LocalDate from, LocalDate to,
			String source, boolean unpaidOnly) {
		ReservationStatus statusFilter = parseStatusFilter(status);
		BookingSource sourceFilter = parseSourceFilter(source);

		return reservations.findAllByOrderByStayCheckInDateDesc().stream()
				.filter(r -> query == null || query.isBlank() || r.matchesQuery(query))
				.filter(r -> statusFilter == null || r.getReservationStatus() == statusFilter)
				.filter(r -> r.getStay().overlapsDateRange(from, to))
				.filter(r -> sourceFilter == null || r.getBookingSource() == sourceFilter)
				.filter(r -> !unpaidOnly || isUnpaidActiveReservation(r))
				.toList();
	}

	@Transactional(readOnly = true)
	public BigDecimal quoteReservation(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults, int children,
			boolean breakfast, boolean parking, boolean transfer, String promoCode, boolean vip) {
		if (roomId == null) {
			throw new IllegalArgumentException("Room is required");
		}
		if (checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
			throw new IllegalArgumentException("Check-out must be after check-in");
		}
		Room room = roomService.getRoom(roomId);
		ReservationExtras extras = new ReservationExtras(breakfast, parking, transfer, null);
		return pricingService.quoteReservation(room, checkIn, checkOut, adults, children, extras, promoCode, vip);
	}

	public Reservation createReservation(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, BigDecimal deposit, String paymentMethod, String actor,
			boolean sendConfirmation) {
		validateNewReservationInputs(guestId, roomId, checkIn, checkOut, adults, children, specialRequests, source);

		Guest guest = guestService.getGuest(guestId);
		Room room = loadReservableRoom(roomId, adults + children);
		ensureRoomAvailable(roomId, checkIn, checkOut, null);

		ReservationExtras extras = new ReservationExtras(breakfast, parking, airportTransfer, clean(specialRequests));
		PriceBreakdown pricing = pricingService.calculatePrice(room, checkIn, checkOut, adults + children, extras,
				promoCode, guest.isVipStatus());

		LocalDateTime now = LocalDateTime.now();
		boolean hasDeposit = deposit != null && deposit.compareTo(BigDecimal.ZERO) > 0;
		Reservation reservation = buildNewReservation(guest, room, checkIn, checkOut, adults, children, extras,
				BookingSource.valueOf(source), pricing, hasDeposit, now);
		reservation = reservations.save(reservation);

		if (hasDeposit) {
			paymentService.recordPayment(reservation, deposit, paymentMethod,
					"DEPOSIT-" + reservation.getReservationCode(), actor, false);
		}

		auditService.recordEvent(HotelEventType.RESERVATION, reservation.getReservationId(), HotelEventAction.CREATED,
				actor, "room=" + room.getRoomNumber() + ", total=" + pricing.totalAmount());
		if (sendConfirmation) {
			notificationService.sendReservationConfirmation(reservation);
		}
		return reservation;
	}

	public Reservation updateReservation(Long id, Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, boolean breakfast, boolean parking, boolean airportTransfer, String specialRequests,
			String source, String promoCode, String actor, boolean notifyGuest) {
		Reservation reservation = getReservation(id);
		validateCommonReservationInputs(roomId, checkIn, checkOut, adults, children, specialRequests, source);
		ensureReservationEditable(reservation);

		Room room = loadReservableRoom(roomId, adults + children);
		ensureRoomAvailable(roomId, checkIn, checkOut, id);

		ReservationExtras extras = new ReservationExtras(breakfast, parking, airportTransfer, clean(specialRequests));
		PriceBreakdown pricing = pricingService.calculatePrice(room, checkIn, checkOut, adults + children, extras,
				promoCode, reservation.getReservationGuest().isVipStatus());
		String changes = describeReservationChanges(reservation, room, checkIn, checkOut, pricing.totalAmount());

		applyUpdatedDetails(reservation, room, checkIn, checkOut, adults, children, extras,
				BookingSource.valueOf(source), pricing);
		reservations.save(reservation);

		auditService.recordEvent(HotelEventType.RESERVATION, id, HotelEventAction.UPDATED, actor, changes);
		if (notifyGuest) {
			notificationService.sendReservationUpdated(reservation, changes);
		}
		return reservation;
	}

	public Reservation cancelReservation(Long id, String reason, boolean waiveFee, boolean refund, String actor,
			boolean notifyGuest) {
		Reservation reservation = getReservation(id);
		validateCancellation(reservation, reason);

		BigDecimal fee = pricingService.calculateCancellationFee(reservation, LocalDate.now(), waiveFee);
		BigDecimal refundAmount = reservation.getBilling().calculateRefundableAmount(fee);
		if (refund && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
			paymentService.recordRefund(reservation, refundAmount, "CANCEL-" + reservation.getReservationCode());
		}

		reservation.markCancelled(refundAmount, refund, LocalDateTime.now());
		reservations.save(reservation);

		auditService.recordEvent(HotelEventType.RESERVATION, id, HotelEventAction.CANCELLED, actor,
				"reason=" + reason.trim() + ", fee=" + fee + ", refund=" + refundAmount);
		if (notifyGuest) {
			notificationService.sendReservationCancelled(reservation, fee, refundAmount);
		}
		return reservation;
	}

	public Reservation checkIn(Long id, int actualAdults, int actualChildren, String documentNumber,
			boolean roomInspected, String notes, String actor, boolean sendWelcome) {
		Reservation reservation = getReservation(id);
		validateCheckIn(reservation, actualAdults, actualChildren, documentNumber, roomInspected);

		reservation.markCheckedIn(actualAdults, actualChildren, documentNumber, LocalDateTime.now());
		reservations.save(reservation);
		guestService.saveGuest(reservation.getReservationGuest());
		roomService.saveRoom(reservation.getReservationRoom());

		auditService.recordEvent(HotelEventType.RESERVATION, id, HotelEventAction.CHECKED_IN, actor,
				"guests=" + (actualAdults + actualChildren) + ", notes=" + clean(notes));
		if (sendWelcome) {
			notificationService.sendCheckInWelcome(reservation);
		}
		return reservation;
	}

	public Reservation checkOut(Long id, BigDecimal minibar, BigDecimal damages, BigDecimal lateFee,
			String paymentMethod, String paymentReference, String actor, boolean emailInvoice) {
		Reservation reservation = getReservation(id);
		validateCheckOut(reservation, minibar, damages, lateFee);

		BigDecimal extraCharges = minibar.add(damages).add(lateFee);
		reservation.getBilling().addCharges(extraCharges);

		BigDecimal balance = reservation.getBilling().getRemainingBalance();
		if (balance.signum() > 0) {
			paymentService.recordPayment(reservation, balance, paymentMethod, paymentReference, actor, false);
		}

		reservation.markCheckedOut(LocalDateTime.now());
		reservations.save(reservation);
		roomService.saveRoom(reservation.getReservationRoom());
		guestService.saveGuest(reservation.getReservationGuest());

		auditService.recordEvent(HotelEventType.RESERVATION, id, HotelEventAction.CHECKED_OUT, actor,
				"extra charges=" + extraCharges + ", total=" + reservation.getBilling().getTotalReservationAmount());
		if (emailInvoice) {
			notificationService.sendCheckoutInvoice(reservation);
		}
		return reservation;
	}

	public PaymentTransaction recordPayment(Long id, BigDecimal amount, String method, String reference, String actor,
			boolean sendReceipt) {
		Reservation reservation = getReservation(id);
		return paymentService.recordPayment(reservation, amount, method, reference, actor, sendReceipt);
	}

	public Guest createGuest(String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendWelcome) {
		return guestService.createGuest(firstName, lastName, email, phone, country, documentNumber, vip, actor,
				sendWelcome);
	}

	public Guest updateGuest(Long id, String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip, String actor, boolean sendNotice) {
		return guestService.updateGuest(id, firstName, lastName, email, phone, country, documentNumber, vip, actor,
				sendNotice);
	}

	public String managementReport(LocalDate from, LocalDate to, boolean includeCancelled, boolean details,
			String format) {
		return reportService.generateManagementReport(from, to, includeCancelled, details, format);
	}

	public void markRoomClean(Long id, boolean inspected, String employee) {
		roomService.markRoomClean(id, inspected, employee);
	}

	@Transactional(readOnly = true)
	public Reservation getReservation(Long id) {
		return reservations.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}

	@Transactional(readOnly = true)
	public Guest getGuest(Long id) {
		return guestService.getGuest(id);
	}

	@Transactional(readOnly = true)
	public List<Room> allRooms() {
		return roomService.allRooms();
	}

	@Transactional(readOnly = true)
	public List<Room> activeRooms() {
		return roomService.activeRooms();
	}

	@Transactional(readOnly = true)
	public List<Guest> allGuests() {
		return guestService.allGuests();
	}

	@Transactional(readOnly = true)
	public List<Reservation> allReservations() {
		return reservations.findAllByOrderByStayCheckInDateDesc();
	}

	@Transactional(readOnly = true)
	public List<PaymentTransaction> payments(Long id) {
		return paymentService.getPaymentsForReservation(id);
	}

	@Transactional(readOnly = true)
	public List<HotelEvent> events() {
		return auditService.recentEvents();
	}

	public List<String> outbox() {
		return notificationService.getOutboxMessages();
	}

	public void clearOutbox() {
		notificationService.clearOutbox();
	}

	private ReservationStatus parseStatusFilter(String status) {
		if (status == null || status.isBlank() || "ALL".equals(status)) {
			return null;
		}
		return ReservationStatus.valueOf(status);
	}

	private BookingSource parseSourceFilter(String source) {
		if (source == null || source.isBlank() || "ALL".equals(source)) {
			return null;
		}
		return BookingSource.valueOf(source.toUpperCase());
	}

	private boolean isUnpaidActiveReservation(Reservation reservation) {
		return reservation.getBilling().getPaymentStatus() != PaymentStatus.PAID
				&& reservation.getReservationStatus() != ReservationStatus.CANCELLED;
	}

	private void validateNewReservationInputs(Long guestId, Long roomId, LocalDate checkIn, LocalDate checkOut,
			int adults, int children, String specialRequests, String source) {
		List<String> errors = new ArrayList<>();
		if (guestId == null) {
			errors.add("Guest is required");
		}
		collectCommonReservationErrors(errors, roomId, checkIn, checkOut, adults, children, specialRequests, source);
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}

	private void validateCommonReservationInputs(Long roomId, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, String specialRequests, String source) {
		List<String> errors = new ArrayList<>();
		collectCommonReservationErrors(errors, roomId, checkIn, checkOut, adults, children, specialRequests, source);
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(String.join("; ", errors));
		}
	}

	private void collectCommonReservationErrors(List<String> errors, Long roomId, LocalDate checkIn, LocalDate checkOut,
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
		if (specialRequests != null && specialRequests.length() > MAX_SPECIAL_REQUESTS_LENGTH) {
			errors.add("Special requests must not exceed 1000 characters");
		}
		boolean validSource = source != null && Arrays.stream(BookingSource.values())
				.anyMatch(s -> s.name().equals(source));
		if (!validSource) {
			errors.add("A valid source is required");
		}
	}

	private Room loadReservableRoom(Long roomId, int totalGuests) {
		Room room = roomService.getRoom(roomId);
		if (!room.isActive()) {
			throw new IllegalStateException("Inactive room cannot be reserved");
		}
		if (!room.canAccommodate(totalGuests)) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}
		return room;
	}

	private void ensureRoomAvailable(Long roomId, LocalDate checkIn, LocalDate checkOut, Long excludedReservationId) {
		boolean occupied = reservations.overlapping(roomId, checkIn, checkOut).stream()
				.anyMatch(existing -> excludedReservationId == null
						|| !Objects.equals(existing.getReservationId(), excludedReservationId));
		if (occupied) {
			throw new IllegalStateException("Room is not available for these dates");
		}
	}

	private Reservation buildNewReservation(Guest guest, Room room, LocalDate checkIn, LocalDate checkOut, int adults,
			int children, ReservationExtras extras, BookingSource source, PriceBreakdown pricing, boolean hasDeposit,
			LocalDateTime now) {
		Reservation reservation = new Reservation();
		reservation.setReservationCode(generateReservationCode(now));
		reservation.setReservationGuest(guest);
		reservation.setReservationRoom(room);
		reservation.setBookingSource(source);
		reservation.getStay().setCheckInDate(checkIn);
		reservation.getStay().setCheckOutDate(checkOut);
		reservation.getStay().setAdults(adults);
		reservation.getStay().setChildren(children);
		reservation.setExtras(extras);
		reservation.getBilling().initializeForNewReservation(pricing);
		reservation.setReservationStatus(hasDeposit ? ReservationStatus.CONFIRMED : ReservationStatus.PENDING);
		reservation.getTimestamps().initialize(now);
		return reservation;
	}

	private String generateReservationCode(LocalDateTime now) {
		return "RSV-" + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + (reservations.count() + 1);
	}

	private void ensureReservationEditable(Reservation reservation) {
		if (reservation.getReservationStatus() == ReservationStatus.CHECKED_OUT
				|| reservation.getReservationStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Completed or cancelled reservation cannot be edited");
		}
	}

	private void applyUpdatedDetails(Reservation reservation, Room room, LocalDate checkIn, LocalDate checkOut,
			int adults, int children, ReservationExtras extras, BookingSource source, PriceBreakdown pricing) {
		reservation.setReservationRoom(room);
		reservation.setBookingSource(source);
		reservation.getStay().setCheckInDate(checkIn);
		reservation.getStay().setCheckOutDate(checkOut);
		reservation.getStay().setAdults(adults);
		reservation.getStay().setChildren(children);
		reservation.setExtras(extras);
		reservation.getBilling().applyPricing(pricing);
		reservation.getTimestamps().markUpdated(LocalDateTime.now());
	}

	private String describeReservationChanges(Reservation reservation, Room newRoom, LocalDate checkIn,
			LocalDate checkOut, BigDecimal newTotal) {
		return "room=" + reservation.getReservationRoom().getRoomNumber() + "->" + newRoom.getRoomNumber()
				+ ", dates=" + reservation.getStay().getCheckInDate() + "/" + reservation.getStay().getCheckOutDate()
				+ "->" + checkIn + "/" + checkOut
				+ ", total=" + reservation.getBilling().getTotalReservationAmount() + "->" + newTotal;
	}

	private void validateCancellation(Reservation reservation, String reason) {
		if (reservation.getReservationStatus() == ReservationStatus.CHECKED_IN
				|| reservation.getReservationStatus() == ReservationStatus.CHECKED_OUT) {
			throw new IllegalStateException("Checked-in or completed stay cannot be cancelled");
		}
		if (reservation.getReservationStatus() == ReservationStatus.CANCELLED) {
			throw new IllegalStateException("Reservation is already cancelled");
		}
		if (reason == null || reason.trim().length() < MIN_CANCELLATION_REASON_LENGTH) {
			throw new IllegalArgumentException("Cancellation reason must have at least 5 characters");
		}
	}

	private void validateCheckIn(Reservation reservation, int actualAdults, int actualChildren, String documentNumber,
			boolean roomInspected) {
		if (reservation.getReservationStatus() != ReservationStatus.CONFIRMED) {
			throw new IllegalStateException("Only confirmed reservations can check in");
		}
		if (!LocalDate.now().equals(reservation.getStay().getCheckInDate())) {
			throw new IllegalStateException("Check-in is allowed only on arrival date");
		}
		if (actualAdults < 1 || !reservation.getReservationRoom().canAccommodate(actualAdults + actualChildren)) {
			throw new IllegalArgumentException("Invalid guest count");
		}
		if (documentNumber == null || documentNumber.trim().length() < MIN_DOCUMENT_NUMBER_LENGTH) {
			throw new IllegalArgumentException("Identity document is required");
		}
		if (!roomInspected || !reservation.getReservationRoom().isRoomClean()) {
			throw new IllegalStateException("Room must be inspected and clean");
		}
	}

	private void validateCheckOut(Reservation reservation, BigDecimal minibar, BigDecimal damages,
			BigDecimal lateFee) {
		if (reservation.getReservationStatus() != ReservationStatus.CHECKED_IN) {
			throw new IllegalStateException("Only checked-in reservations can check out");
		}
		if (minibar == null || minibar.signum() < 0
				|| damages == null || damages.signum() < 0
				|| lateFee == null || lateFee.signum() < 0) {
			throw new IllegalArgumentException("Charges cannot be negative");
		}
	}

	private String clean(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}
}
