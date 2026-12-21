package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.QuoteRequest;
import gr.uoi.cse.hotel.service.PricingService;
import gr.uoi.cse.hotel.service.RoomService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Handles price quotation requests in the web UI.
 * Primary reason to change: quotation page form fields or presentation attributes change.
 */
@Controller
@RequestMapping("/quote")
public class QuoteController {

	private final PricingService pricingService;
	private final RoomService roomService;

	public QuoteController(PricingService pricingService, RoomService roomService) {
		this.pricingService = pricingService;
		this.roomService = roomService;
	}

	@GetMapping
	public String showQuote(@ModelAttribute QuoteRequest request, Model model) {
		model.addAttribute("rooms", roomService.activeRooms());
		if (request.getRoomId() != null) {
			try {
				model.addAttribute("quote", pricingService.quoteReservation(request));
			} catch (IllegalArgumentException | IllegalStateException ex) {
				model.addAttribute("error", ex.getMessage());
			}
		}
		return "quote";
	}
}
