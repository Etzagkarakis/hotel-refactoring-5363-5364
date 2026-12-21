package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

/**
 * Manages pre-arrival reservation booking, modification, cancellation, and search queries.
 * Primary reason to change: booking channel workflows, room availability rules, or reservation modification policies change.
 */
@Service
@Transactional
public class ReservationService {

	private final ReservationRepository reservations;
	private final ReservationValidator validator;
	private final RoomService roomService;
	private final GuestService guestService;
	private final PricingService pricingService;
	private final PaymentService paymentService;
	private final AuditService auditService;
	private final NotificationService notificationService;

	public ReservationService(ReservationRepository reservations, ReservationValidator validator,
			RoomService roomService, GuestService guestService, PricingService pricingService,
			PaymentService paymentService, AuditService auditService, NotificationService notificationService) {
		this.reservations = reservations;
		this.validator = validator;
		this.roomService = roomService;
		this.guestService = guestService;
		this.pricingService = pricingService;
		this.paymentService = paymentService;
		this.auditService = auditService;
		this.notificationService = notificationService;
	}

	@Transactional(readOnly = true)
	public List<Reservation> allReservations() {
		return reservations.findAllByOrderByStayCheckInDateDesc();
	}

	@Transactional(readOnly = true)
	public Reservation getReservation(Long id) {
		return reservations.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("Reservation not found"));
	}

	@Transactional(readOnly = true)
	public List<Reservation> searchReservations(ReservationSearchCriteria criteria) {
		ReservationStatus statusFilter = parseStatusFilter(criteria.getStatus());
		BookingSource sourceFilter = parseSourceFilter(criteria.getSource());
		String query = criteria.getQuery();

		return reservations.findAllByOrderByStayCheckInDateDesc().stream()
				.filter(r -> query == null || query.isBlank() || r.matchesQuery(query))
				.filter(r -> statusFilter == null || r.getReservationStatus() == statusFilter)
				.filter(r -> r.getStay().overlapsDateRange(criteria.getFrom(), criteria.getTo()))
				.filter(r -> sourceFilter == null || r.getBookingSource() == sourceFilter)
				.filter(r -> !criteria.isUnpaidOnly() || isUnpaidActiveReservation(r))
				.toList();
	}

	public Reservation createReservation(CreateReservationRequest request) {
		validator.validateCreate(request);

		Guest guest = guestService.getGuest(request.getGuestId());
		Room room = loadReservableRoom(request.getRoomId(), request.getAdults() + request.getChildren());
		StayDetails stay = request.toStayDetails();
		ensureRoomAvailable(request.getRoomId(), stay, null);

		PriceBreakdown pricing = pricingService.calculatePrice(
				room, stay, request.toExtras(), request.getPromoCode(), guest.isVipStatus());

		Reservation reservation = reservations.save(buildNewReservation(guest, room, request, pricing));
		recordInitialDepositIfPresent(reservation, request);

		auditService.recordEvent(HotelEventType.RESERVATION, reservation.getReservationId(), HotelEventAction.CREATED,
				request.getActor(), "room=" + room.getRoomNumber() + ", total=" + pricing.totalAmount());
		if (request.isSendConfirmation()) {
			notificationService.sendReservationConfirmation(reservation);
		}
		return reservation;
	}

	public Reservation updateReservation(Long id, UpdateReservationRequest request) {
		Reservation reservation = getReservation(id);
		validator.validateUpdate(reservation, request);

		Room room = loadReservableRoom(request.getRoomId(), request.getAdults() + request.getChildren());
		StayDetails stay = request.toStayDetails();
		ensureRoomAvailable(request.getRoomId(), stay, id);

		PriceBreakdown pricing = pricingService.calculatePrice(
				room, stay, request.toExtras(), request.getPromoCode(),
				reservation.getReservationGuest().isVipStatus());
		String changes = describeReservationChanges(reservation, room, request, pricing.totalAmount());

		applyUpdatedDetails(reservation, room, request, pricing);
		reservations.save(reservation);

		auditService.recordEvent(HotelEventType.RESERVATION, id, HotelEventAction.UPDATED, request.getActor(), changes);
		if (request.isNotifyGuest()) {
			notificationService.sendReservationUpdated(reservation, changes);
		}
		return reservation;
	}

	public Reservation cancelReservation(Long id, CancelReservationRequest request) {
		Reservation reservation = getReservation(id);
		validator.validateCancellation(reservation, request);

		BigDecimal fee = pricingService.calculateCancellationFee(reservation, LocalDate.now(), request.isWaiveFee());
		BigDecimal refundAmount = reservation.getBilling().calculateRefundableAmount(fee);
		if (request.isRefund() && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
			paymentService.recordRefund(reservation, refundAmount, "CANCEL-" + reservation.getReservationCode());
		}

		reservation.markCancelled(refundAmount, request.isRefund(), LocalDateTime.now());
		reservations.save(reservation);

		auditService.recordEvent(HotelEventType.RESERVATION, id, HotelEventAction.CANCELLED, request.getActor(),
				"reason=" + request.getReason().trim() + ", fee=" + fee + ", refund=" + refundAmount);
		if (request.isNotifyGuest()) {
			notificationService.sendReservationCancelled(reservation, fee, refundAmount);
		}
		return reservation;
	}

	private Room loadReservableRoom(Long roomId, int totalGuests) {
		Room room = roomService.getRoom(roomId);
		validator.validateRoomEligibility(room, totalGuests);
		return room;
	}

	private void ensureRoomAvailable(Long roomId, StayDetails stay, Long excludedReservationId) {
		boolean occupied = reservations.overlapping(roomId, stay.getCheckInDate(), stay.getCheckOutDate()).stream()
				.anyMatch(existing -> excludedReservationId == null
						|| !Objects.equals(existing.getReservationId(), excludedReservationId));
		if (occupied) {
			throw new IllegalStateException("Room is not available for these dates");
		}
	}

	private Reservation buildNewReservation(Guest guest, Room room, CreateReservationRequest request,
			PriceBreakdown pricing) {
		LocalDateTime now = LocalDateTime.now();
		boolean hasDeposit = request.getDeposit() != null && request.getDeposit().compareTo(BigDecimal.ZERO) > 0;

		Reservation reservation = new Reservation();
		reservation.setReservationCode(generateReservationCode(now));
		reservation.setReservationGuest(guest);
		reservation.setReservationRoom(room);
		reservation.setBookingSource(BookingSource.valueOf(request.getSource()));
		reservation.setStay(request.toStayDetails());
		reservation.setExtras(request.toExtras());
		reservation.getBilling().initializeForNewReservation(pricing);
		reservation.setReservationStatus(hasDeposit ? ReservationStatus.CONFIRMED : ReservationStatus.PENDING);
		reservation.getTimestamps().initialize(now);
		return reservation;
	}

	private void recordInitialDepositIfPresent(Reservation reservation, CreateReservationRequest request) {
		if (request.getDeposit() != null && request.getDeposit().compareTo(BigDecimal.ZERO) > 0) {
			PaymentRequest depositPayment = new PaymentRequest(
					request.getDeposit(), request.getPaymentMethod(),
					"DEPOSIT-" + reservation.getReservationCode(), request.getActor(), false);
			paymentService.recordPayment(reservation, depositPayment);
		}
	}

	private String generateReservationCode(LocalDateTime now) {
		return "RSV-" + now.format(DateTimeFormatter.ofPattern("yyMMddHHmmss")) + "-" + (reservations.count() + 1);
	}

	private void applyUpdatedDetails(Reservation reservation, Room room, UpdateReservationRequest request,
			PriceBreakdown pricing) {
		reservation.setReservationRoom(room);
		reservation.setBookingSource(BookingSource.valueOf(request.getSource()));
		reservation.setStay(request.toStayDetails());
		reservation.setExtras(request.toExtras());
		reservation.getBilling().applyPricing(pricing);
		reservation.getTimestamps().markUpdated(LocalDateTime.now());
	}

	private String describeReservationChanges(Reservation reservation, Room newRoom, UpdateReservationRequest request,
			BigDecimal newTotal) {
		return "room=" + reservation.getReservationRoom().getRoomNumber() + "->" + newRoom.getRoomNumber()
				+ ", dates=" + reservation.getStay().getCheckInDate() + "/" + reservation.getStay().getCheckOutDate()
				+ "->" + request.getCheckIn() + "/" + request.getCheckOut()
				+ ", total=" + reservation.getBilling().getTotalReservationAmount() + "->" + newTotal;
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
}
