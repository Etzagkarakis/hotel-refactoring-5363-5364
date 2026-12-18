package gr.uoi.cse.hotel.service;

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
	void calculatesFullPriceBreakdownWithSeasonalWeekendExtrasAndStackedDiscounts() {
		// Friday July 2 to Friday July 9 (7 nights in peak season, including Fri + Sat)
		// 5 peak weekdays: 5 * 140 = 700; 2 peak weekend nights: 2 * (140 * 1.15 = 161) = 322 -> room = 1022.00
		// Extras: breakfast (2 guests * 7 * 12 = 168) + parking (7 * 8 = 56) + transfer (45) = 269.00
		// Subtotal = 1291.00
		// Discounts: VIP 10% of 1291 = 129.10 + SUMMER10 10% of 1022 = 102.20 + 7-night 7% of 1022 = 71.54 -> 302.84
		// Total = 1291.00 - 302.84 = 988.16
		ReservationExtras extras = new ReservationExtras(true, true, true, null);
		PriceBreakdown breakdown = pricingService.calculatePrice(
				room, LocalDate.of(2027, 7, 2), LocalDate.of(2027, 7, 9), 2, extras, "SUMMER10", true);

		assertEquals(new BigDecimal("1022.00"), breakdown.roomAmount());
		assertEquals(new BigDecimal("269.00"), breakdown.extrasCost());
		assertEquals(new BigDecimal("302.84"), breakdown.discountAmount());
		assertEquals(new BigDecimal("988.16"), breakdown.totalAmount());
	}

	@Test
	void validatesDatesAndOccupancyWhenQuoting() {
		ReservationExtras noExtras = new ReservationExtras(false, false, false, null);

		assertThrows(IllegalArgumentException.class, () -> pricingService.quoteReservation(
				room, LocalDate.of(2027, 3, 5), LocalDate.of(2027, 3, 5), 1, 0, noExtras, null, false));

		assertThrows(IllegalArgumentException.class, () -> pricingService.quoteReservation(
				room, LocalDate.of(2027, 3, 5), LocalDate.of(2027, 3, 7), 2, 1, noExtras, null, false));
	}

	@Test
	void calculatesCancellationFeesAcrossNoticeTiers() {
		Reservation reservation = new Reservation();
		reservation.getStay().setCheckInDate(LocalDate.of(2027, 5, 10));
		reservation.getStay().setCheckOutDate(LocalDate.of(2027, 5, 14)); // 4 nights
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
