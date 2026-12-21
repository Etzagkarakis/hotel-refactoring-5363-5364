package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.*;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.service.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Handles HTTP requests for reservation search, booking, editing, payments,
 * cancellations, check-ins, and check-outs.
 * Primary reason to change: reservation UI routes, form workflows, or view attributes change.
 */
@Controller
@RequestMapping("/reservations")
public class ReservationController {

	private final ReservationService reservationService;
	private final StayService stayService;
	private final PaymentService paymentService;
	private final RoomService roomService;
	private final GuestService guestService;

	public ReservationController(ReservationService reservationService, StayService stayService,
			PaymentService paymentService, RoomService roomService, GuestService guestService) {
		this.reservationService = reservationService;
		this.stayService = stayService;
		this.paymentService = paymentService;
		this.roomService = roomService;
		this.guestService = guestService;
	}

	@GetMapping
	public String listReservations(@ModelAttribute ReservationSearchCriteria criteria, Model model) {
		model.addAttribute("reservations", reservationService.searchReservations(criteria));
		model.addAttribute("statuses", ReservationStatus.values());
		return "reservations";
	}

	@GetMapping("/new")
	public String showCreateForm(Model model) {
		populateReservationChoices(model);
		return "reservation-form";
	}

	@PostMapping
	public String createReservation(@ModelAttribute CreateReservationRequest request,
			RedirectAttributes redirectAttributes) {
		try {
			Reservation created = reservationService.createReservation(request);
			redirectAttributes.addFlashAttribute("message",
					"Reservation " + created.getReservationCode() + " created");
			return "redirect:/reservations/" + created.getReservationId();
		} catch (IllegalArgumentException | IllegalStateException ex) {
			redirectAttributes.addFlashAttribute("error", ex.getMessage());
			return "redirect:/reservations/new";
		}
	}

	@GetMapping("/{id}")
	public String showReservationDetail(@PathVariable Long id, Model model) {
		model.addAttribute("reservation", reservationService.getReservation(id));
		model.addAttribute("payments", paymentService.getPaymentsForReservation(id));
		return "reservation-detail";
	}

	@GetMapping("/{id}/edit")
	public String showEditForm(@PathVariable Long id, Model model) {
		model.addAttribute("reservation", reservationService.getReservation(id));
		populateReservationChoices(model);
		return "reservation-form";
	}

	@PostMapping("/{id}")
	public String updateReservation(@PathVariable Long id, @ModelAttribute UpdateReservationRequest request,
			RedirectAttributes redirectAttributes) {
		try {
			reservationService.updateReservation(id, request);
			redirectAttributes.addFlashAttribute("message", "Reservation updated");
			return "redirect:/reservations/" + id;
		} catch (IllegalArgumentException | IllegalStateException ex) {
			redirectAttributes.addFlashAttribute("error", ex.getMessage());
			return "redirect:/reservations/" + id + "/edit";
		}
	}

	@PostMapping("/{id}/cancel")
	public String cancelReservation(@PathVariable Long id, @ModelAttribute CancelReservationRequest request,
			RedirectAttributes redirectAttributes) {
		return executeDetailAction(id, redirectAttributes, "Reservation cancelled",
				() -> reservationService.cancelReservation(id, request));
	}

	@PostMapping("/{id}/check-in")
	public String checkIn(@PathVariable Long id, @ModelAttribute CheckInRequest request,
			RedirectAttributes redirectAttributes) {
		return executeDetailAction(id, redirectAttributes, "Guest checked in",
				() -> stayService.checkIn(id, request));
	}

	@PostMapping("/{id}/check-out")
	public String checkOut(@PathVariable Long id, @ModelAttribute CheckOutRequest request,
			RedirectAttributes redirectAttributes) {
		return executeDetailAction(id, redirectAttributes, "Guest checked out",
				() -> stayService.checkOut(id, request));
	}

	@PostMapping("/{id}/payments")
	public String recordPayment(@PathVariable Long id, @ModelAttribute PaymentRequest request,
			RedirectAttributes redirectAttributes) {
		return executeDetailAction(id, redirectAttributes, "Payment recorded",
				() -> paymentService.recordPayment(id, request));
	}

	private String executeDetailAction(Long reservationId, RedirectAttributes redirectAttributes,
			String successMessage, Runnable action) {
		try {
			action.run();
			redirectAttributes.addFlashAttribute("message", successMessage);
		} catch (IllegalArgumentException | IllegalStateException ex) {
			redirectAttributes.addFlashAttribute("error", ex.getMessage());
		}
		return "redirect:/reservations/" + reservationId;
	}

	private void populateReservationChoices(Model model) {
		model.addAttribute("rooms", roomService.activeRooms());
		model.addAttribute("guests", guestService.allGuests());
	}
}
