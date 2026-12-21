package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.RoomService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Handles housekeeping room actions from the web UI.
 * Primary reason to change: room housekeeping web actions or redirects change.
 */
@Controller
@RequestMapping("/rooms")
public class RoomController {

	private final RoomService roomService;

	public RoomController(RoomService roomService) {
		this.roomService = roomService;
	}

	@PostMapping("/{id}/clean")
	public String markRoomClean(@PathVariable Long id,
			@RequestParam(defaultValue = "false") boolean inspected,
			@RequestParam(defaultValue = "housekeeping") String employee,
			RedirectAttributes redirectAttributes) {
		try {
			roomService.markRoomClean(id, inspected, employee);
			redirectAttributes.addFlashAttribute("message", "Room marked clean");
		} catch (IllegalArgumentException | IllegalStateException ex) {
			redirectAttributes.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/";
	}
}
