package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.model.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PricingServiceTest {

	private final PricingService pricingService = new PricingService();
	private final Room room = new Room("102", RoomType.DOUBLE, 2, new BigDecimal("100"));

	@Test
	void calculatesTwoOrdinaryWeekNights() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				1, 0, false, false, false, null, false);
		assertEquals(new BigDecimal("200.00"), pricingService.quoteReservation(room, request));
	}

	@Test
	void addsBreakfastPerPersonPerNight() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				2, 0, true, false, false, null, false);
		assertEquals(new BigDecimal("248.00"), pricingService.quoteReservation(room, request));
	}

	@Test
	void appliesVipDiscountToRoomAndExtras() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 2, 3),
				1, 0, true, false, false, null, true);
		assertEquals(new BigDecimal("201.60"), pricingService.quoteReservation(room, request));
	}

	@Test
	void includesFridayWeekendSurcharge() {
		QuoteRequest request = new QuoteRequest(1L, LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 6),
				1, 0, false, false, false, null, false);
		assertEquals(new BigDecimal("115.00"), pricingService.quoteReservation(room, request));
	}

	@Test
	void calculatesFullPriceBreakdownWithSeasonalWeekendExtrasAndStackedDiscounts() {
		StayDetails stay = new StayDetails();
		stay.setCheckInDate(LocalDate.of(2027, 7, 2));
		stay.setCheckOutDate(LocalDate.of(2027, 7, 9));
		stay.setAdults(2);
		stay.setChildren(0);

		ReservationExtras extras = new ReservationExtras(true, true, true, null);
		PriceBreakdown breakdown = pricingService.calculatePrice(room, stay, extras, "SUMMER10", true);

		assertEquals(new BigDecimal("1022.00"), breakdown.roomAmount());
		assertEquals(new BigDecimal("269.00"), breakdown.extrasCost());
		assertEquals(new BigDecimal("302.84"), breakdown.discountAmount());
		assertEquals(new BigDecimal("988.16"), breakdown.totalAmount());
	}

	@Test
	void validatesDatesAndOccupancyWhenQuoting() {
		QuoteRequest reversedDates = new QuoteRequest(1L, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 3),
				1, 0, false, false, false, null, false);
		assertThrows(IllegalArgumentException.class, () -> pricingService.quoteReservation(room, reversedDates));

		QuoteRequest overflow = new QuoteRequest(1L, LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 6),
				2, 1, false, false, false, null, false);
		assertThrows(IllegalArgumentException.class, () -> pricingService.quoteReservation(room, overflow));
	}

	@Test
	void calculatesCancellationFeesAcrossNoticeTiers() {
		Reservation reservation = new Reservation();
		reservation.getStay().setCheckInDate(LocalDate.of(2027, 5, 10));
		reservation.getStay().setCheckOutDate(LocalDate.of(2027, 5, 14));
		reservation.getBilling().setRoomAmount(new BigDecimal("400.00"));
		reservation.getBilling().setTotalReservationAmount(new BigDecimal("460.00"));

		assertEquals(0, new BigDecimal("460.00").compareTo(
				pricingService.calculateCancellationFee(reservation, LocalDate.of(2027, 5, 10), false)));
		assertEquals(0, new BigDecimal("230.00").compareTo(
				pricingService.calculateCancellationFee(reservation, LocalDate.of(2027, 5, 8), false)));
		assertEquals(0, new BigDecimal("100.00").compareTo(
				pricingService.calculateCancellationFee(reservation, LocalDate.of(2027, 5, 5), false)));
		assertEquals(0, BigDecimal.ZERO.compareTo(
				pricingService.calculateCancellationFee(reservation, LocalDate.of(2027, 5, 1), false)));
		assertEquals(0, BigDecimal.ZERO.compareTo(
				pricingService.calculateCancellationFee(reservation, LocalDate.of(2027, 5, 10), true)));
	}
}
