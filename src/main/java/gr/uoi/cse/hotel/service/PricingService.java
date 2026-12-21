package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.model.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.ChronoUnit;

/**
 * Calculates reservation quotations, seasonal/weekend surcharges, extra service costs,
 * promotional/loyalty discounts, and cancellation fees.
 * Primary reason to change: management introduces or updates pricing, discount, or cancellation fee policies.
 */
@Service
public class PricingService {

	private static final BigDecimal PEAK_SEASON_MULTIPLIER = new BigDecimal("1.40");
	private static final BigDecimal SHOULDER_SEASON_MULTIPLIER = new BigDecimal("1.20");
	private static final BigDecimal WEEKEND_MULTIPLIER = new BigDecimal("1.15");

	private static final BigDecimal BREAKFAST_RATE_PER_GUEST_PER_NIGHT = new BigDecimal("12");
	private static final BigDecimal PARKING_RATE_PER_NIGHT = new BigDecimal("8");
	private static final BigDecimal AIRPORT_TRANSFER_FLAT_FEE = new BigDecimal("45");

	private static final BigDecimal VIP_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final String SUMMER_PROMO_CODE = "SUMMER10";
	private static final BigDecimal SUMMER_PROMO_DISCOUNT_RATE = new BigDecimal("0.10");
	private static final int LONG_STAY_THRESHOLD_NIGHTS = 7;
	private static final BigDecimal LONG_STAY_DISCOUNT_RATE = new BigDecimal("0.07");

	private static final BigDecimal SHORT_NOTICE_CANCELLATION_RATE = new BigDecimal("0.50");

	private final RoomService roomService;

	public PricingService() {
		this(null);
	}

	@Autowired
	public PricingService(RoomService roomService) {
		this.roomService = roomService;
	}

	@Transactional(readOnly = true)
	public BigDecimal quoteReservation(QuoteRequest request) {
		if (request.getRoomId() == null) {
			throw new IllegalArgumentException("Room is required");
		}
		if (request.getCheckIn() == null || request.getCheckOut() == null
				|| !request.getCheckOut().isAfter(request.getCheckIn())) {
			throw new IllegalArgumentException("Check-out must be after check-in");
		}
		Room room = roomService.getRoom(request.getRoomId());
		return quoteReservation(room, request);
	}

	public BigDecimal quoteReservation(Room room, QuoteRequest request) {
		if (request.getCheckIn() == null || request.getCheckOut() == null
				|| !request.getCheckOut().isAfter(request.getCheckIn())) {
			throw new IllegalArgumentException("Check-out must be after check-in");
		}
		int totalGuests = request.getAdults() + request.getChildren();
		if (request.getAdults() < 1 || !room.canAccommodate(totalGuests)) {
			throw new IllegalArgumentException("Guest count exceeds room capacity");
		}

		StayDetails stay = new StayDetails();
		stay.setCheckInDate(request.getCheckIn());
		stay.setCheckOutDate(request.getCheckOut());
		stay.setAdults(request.getAdults());
		stay.setChildren(request.getChildren());

		return calculatePrice(room, stay, request.toExtras(), request.getPromoCode(), request.isVip()).totalAmount();
	}

	public PriceBreakdown calculatePrice(Room room, StayDetails stay, ReservationExtras extras, String promoCode,
			boolean vip) {
		long nights = stay.getNights();
		int totalGuests = stay.getAdults() + stay.getChildren();

		BigDecimal roomAmount = calculateRoomAmount(room.getRoomBasePrice(), stay.getCheckInDate(), nights);
		BigDecimal extrasCost = calculateExtrasCost(extras, totalGuests, nights);
		BigDecimal subtotal = roomAmount.add(extrasCost);
		BigDecimal discount = calculateDiscount(roomAmount, subtotal, nights, promoCode, vip);
		return PriceBreakdown.of(roomAmount, extrasCost, discount);
	}

	public BigDecimal calculateCancellationFee(Reservation reservation, LocalDate cancellationDate, boolean waiveFee) {
		if (waiveFee) {
			return BigDecimal.ZERO;
		}
		long daysBeforeArrival = ChronoUnit.DAYS.between(cancellationDate, reservation.getStay().getCheckInDate());
		if (daysBeforeArrival < 1) {
			return reservation.getBilling().getTotalReservationAmount();
		}
		if (daysBeforeArrival < 3) {
			return reservation.getBilling().getTotalReservationAmount().multiply(SHORT_NOTICE_CANCELLATION_RATE);
		}
		if (daysBeforeArrival < 7) {
			long stayNights = Math.max(1, reservation.getStay().getNights());
			return reservation.getBilling().getRoomAmount()
					.divide(BigDecimal.valueOf(stayNights), 2, RoundingMode.HALF_UP);
		}
		return BigDecimal.ZERO;
	}

	private BigDecimal calculateRoomAmount(BigDecimal basePrice, LocalDate checkIn, long nights) {
		BigDecimal total = BigDecimal.ZERO;
		for (int i = 0; i < nights; i++) {
			total = total.add(calculateNightlyRate(basePrice, checkIn.plusDays(i)));
		}
		return total;
	}

	private BigDecimal calculateNightlyRate(BigDecimal basePrice, LocalDate date) {
		BigDecimal rate = basePrice;
		if (isPeakSeason(date)) {
			rate = rate.multiply(PEAK_SEASON_MULTIPLIER);
		} else if (isShoulderSeason(date)) {
			rate = rate.multiply(SHOULDER_SEASON_MULTIPLIER);
		}
		if (isWeekendNight(date)) {
			rate = rate.multiply(WEEKEND_MULTIPLIER);
		}
		return rate;
	}

	private boolean isPeakSeason(LocalDate date) {
		Month month = date.getMonth();
		return month == Month.JULY || month == Month.AUGUST;
	}

	private boolean isShoulderSeason(LocalDate date) {
		Month month = date.getMonth();
		return month == Month.JUNE || month == Month.SEPTEMBER;
	}

	private boolean isWeekendNight(LocalDate date) {
		DayOfWeek day = date.getDayOfWeek();
		return day == DayOfWeek.FRIDAY || day == DayOfWeek.SATURDAY;
	}

	private BigDecimal calculateExtrasCost(ReservationExtras extras, int totalGuests, long nights) {
		BigDecimal extrasCost = BigDecimal.ZERO;
		if (extras.isIncludesBreakfast()) {
			extrasCost = extrasCost.add(
					BREAKFAST_RATE_PER_GUEST_PER_NIGHT.multiply(BigDecimal.valueOf(totalGuests * nights)));
		}
		if (extras.isIncludesParking()) {
			extrasCost = extrasCost.add(PARKING_RATE_PER_NIGHT.multiply(BigDecimal.valueOf(nights)));
		}
		if (extras.isIncludesAirportTransfer()) {
			extrasCost = extrasCost.add(AIRPORT_TRANSFER_FLAT_FEE);
		}
		return extrasCost;
	}

	private BigDecimal calculateDiscount(BigDecimal roomAmount, BigDecimal subtotal, long nights, String promoCode,
			boolean vip) {
		BigDecimal discount = BigDecimal.ZERO;
		if (vip) {
			discount = discount.add(subtotal.multiply(VIP_DISCOUNT_RATE));
		}
		if (SUMMER_PROMO_CODE.equalsIgnoreCase(promoCode)) {
			discount = discount.add(roomAmount.multiply(SUMMER_PROMO_DISCOUNT_RATE));
		}
		if (nights >= LONG_STAY_THRESHOLD_NIGHTS) {
			discount = discount.add(roomAmount.multiply(LONG_STAY_DISCOUNT_RATE));
		}
		return discount;
	}
}
