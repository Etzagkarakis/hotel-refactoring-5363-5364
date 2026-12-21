package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.NotificationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Displays and clears the simulated email outbox in the web UI.
 * Primary reason to change: outbox page presentation or outbox management actions change.
 */
@Controller
@RequestMapping("/outbox")
public class OutboxController {

	private final NotificationService notificationService;

	public OutboxController(NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@GetMapping
	public String showOutbox(Model model) {
		model.addAttribute("messages", notificationService.getOutboxMessages());
		return "outbox";
	}

	@PostMapping("/clear")
	public String clearOutbox() {
		notificationService.clearOutbox();
		return "redirect:/outbox";
	}
}
