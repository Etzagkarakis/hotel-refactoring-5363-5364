package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.AuditService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Displays operational audit events in the web UI.
 * Primary reason to change: audit event log page presentation or filtering changes.
 */
@Controller
@RequestMapping("/events")
public class EventController {

	private final AuditService auditService;

	public EventController(AuditService auditService) {
		this.auditService = auditService;
	}

	@GetMapping
	public String listEvents(Model model) {
		model.addAttribute("events", auditService.recentEvents());
		return "events";
	}
}
