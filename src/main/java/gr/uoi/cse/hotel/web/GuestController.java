package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.service.GuestService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Handles HTTP requests for listing, registering, and editing guests.
 * Primary reason to change: guest directory UI routes or guest form workflows change.
 */
@Controller
@RequestMapping("/guests")
public class GuestController {

	private final GuestService guestService;

	public GuestController(GuestService guestService) {
		this.guestService = guestService;
	}

	@GetMapping
	public String listGuests(Model model) {
		model.addAttribute("guests", guestService.allGuests());
		return "guests";
	}

	@GetMapping("/new")
	public String showCreateForm() {
		return "guest-form";
	}

	@GetMapping("/{id}/edit")
	public String showEditForm(@PathVariable Long id, Model model) {
		model.addAttribute("guest", guestService.getGuest(id));
		return "guest-form";
	}

	@PostMapping
	public String createGuest(@ModelAttribute GuestRequest request, RedirectAttributes redirectAttributes) {
		try {
			guestService.createGuest(request);
			redirectAttributes.addFlashAttribute("message", "Guest created");
			return "redirect:/guests";
		} catch (IllegalArgumentException | IllegalStateException ex) {
			redirectAttributes.addFlashAttribute("error", ex.getMessage());
			return "redirect:/guests/new";
		}
	}

	@PostMapping("/{id}")
	public String updateGuest(@PathVariable Long id, @ModelAttribute GuestRequest request,
			RedirectAttributes redirectAttributes) {
		try {
			guestService.updateGuest(id, request);
			redirectAttributes.addFlashAttribute("message", "Guest updated");
			return "redirect:/guests";
		} catch (IllegalArgumentException | IllegalStateException ex) {
			redirectAttributes.addFlashAttribute("error", ex.getMessage());
			return "redirect:/guests/" + id + "/edit";
		}
	}
}
