package gr.uoi.cse.hotel.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record PriceBreakdown(
		BigDecimal roomAmount,
		BigDecimal extrasCost,
		BigDecimal discountAmount,
		BigDecimal totalAmount) {

	public static PriceBreakdown of(BigDecimal roomAmount, BigDecimal extrasCost, BigDecimal discountAmount) {
		BigDecimal total = roomAmount.add(extrasCost).subtract(discountAmount).setScale(2, RoundingMode.HALF_UP);
		return new PriceBreakdown(
				roomAmount.setScale(2, RoundingMode.HALF_UP),
				extrasCost.setScale(2, RoundingMode.HALF_UP),
				discountAmount.setScale(2, RoundingMode.HALF_UP),
				total);
	}
}
