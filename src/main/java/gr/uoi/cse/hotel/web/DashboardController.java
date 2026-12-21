package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.service.GuestService;
import gr.uoi.cse.hotel.service.ReservationService;
import gr.uoi.cse.hotel.service.RoomService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Renders the main hotel operations overview dashboard.
 * Primary reason to change: dashboard summary cards or overview data requirements change.
 */
@Controller
public class DashboardController {

	private final ReservationService reservationService;
	private final RoomService roomService;
	private final GuestService guestService;

	public DashboardController(ReservationService reservationService, RoomService roomService,
			GuestService guestService) {
		this.reservationService = reservationService;
		this.roomService = roomService;
		this.guestService = guestService;
	}

	@GetMapping("/")
	public String dashboard(Model model) {
		model.addAttribute("reservations", reservationService.allReservations());
		model.addAttribute("rooms", roomService.allRooms());
		model.addAttribute("guests", guestService.allGuests());
		return "dashboard";
	}
}
