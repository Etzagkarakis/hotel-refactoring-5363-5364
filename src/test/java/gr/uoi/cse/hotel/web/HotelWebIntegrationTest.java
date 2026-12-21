package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.Reservation;
import gr.uoi.cse.hotel.model.ReservationStatus;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.repository.GuestRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HotelWebIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RoomRepository rooms;

	@Autowired
	private GuestRepository guests;

	@Autowired
	private ReservationRepository reservations;

	@Test
	void rendersAllPrimaryViewsWithoutTemplateErrors() throws Exception {
		Guest maria = guests.findByGuestEmailIgnoreCase("maria@example.com").orElseThrow();
		Room doubleRoom = rooms.findByRoomNumber("102").orElseThrow();

		mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(view().name("dashboard"))
				.andExpect(content().string(containsString("Hotel Operations")))
				.andExpect(content().string(containsString("102")));

		mockMvc.perform(get("/reservations"))
				.andExpect(status().isOk())
				.andExpect(view().name("reservations"));

		mockMvc.perform(get("/reservations/new"))
				.andExpect(status().isOk())
				.andExpect(view().name("reservation-form"))
				.andExpect(content().string(containsString("Maria Nikolaou")));

		mockMvc.perform(get("/quote"))
				.andExpect(status().isOk())
				.andExpect(view().name("quote"));

		mockMvc.perform(get("/quote")
				.param("roomId", doubleRoom.getRoomId().toString())
				.param("checkIn", LocalDate.now().plusDays(10).toString())
				.param("checkOut", LocalDate.now().plusDays(12).toString())
				.param("adults", "2"))
				.andExpect(status().isOk())
				.andExpect(view().name("quote"))
				.andExpect(model().attributeExists("quote"));

		mockMvc.perform(get("/guests"))
				.andExpect(status().isOk())
				.andExpect(view().name("guests"))
				.andExpect(content().string(containsString("Maria Nikolaou")))
				.andExpect(content().string(containsString("maria@example.com")));

		mockMvc.perform(get("/guests/new"))
				.andExpect(status().isOk())
				.andExpect(view().name("guest-form"));

		mockMvc.perform(get("/guests/" + maria.getGuestId() + "/edit"))
				.andExpect(status().isOk())
				.andExpect(view().name("guest-form"))
				.andExpect(content().string(containsString("/guests/" + maria.getGuestId())))
				.andExpect(content().string(containsString("AA12345")));

		mockMvc.perform(get("/reports"))
				.andExpect(status().isOk())
				.andExpect(view().name("reports"));

		mockMvc.perform(get("/events"))
				.andExpect(status().isOk())
				.andExpect(view().name("events"));

		mockMvc.perform(get("/outbox"))
				.andExpect(status().isOk())
				.andExpect(view().name("outbox"));
	}

	@Test
	void reservationLifecycleViewsAndActionsWorkEndToEnd() throws Exception {
		Guest maria = guests.findByGuestEmailIgnoreCase("maria@example.com").orElseThrow();
		Room doubleRoom = rooms.findByRoomNumber("102").orElseThrow();
		LocalDate checkIn = LocalDate.now().plusDays(14);
		LocalDate checkOut = LocalDate.now().plusDays(17);

		mockMvc.perform(post("/reservations")
				.param("guestId", maria.getGuestId().toString())
				.param("roomId", doubleRoom.getRoomId().toString())
				.param("checkIn", checkIn.toString())
				.param("checkOut", checkOut.toString())
				.param("adults", "2")
				.param("children", "0")
				.param("breakfast", "true")
				.param("parking", "false")
				.param("airportTransfer", "true")
				.param("specialRequests", "High floor")
				.param("source", "DIRECT")
				.param("deposit", "50.00")
				.param("paymentMethod", "CARD"))
				.andExpect(status().is3xxRedirection());

		Reservation created = reservations.findAllByOrderByStayCheckInDateDesc().get(0);
		Long id = created.getReservationId();
		assertEquals(ReservationStatus.CONFIRMED, created.getReservationStatus());

		mockMvc.perform(get("/reservations/" + id))
				.andExpect(status().isOk())
				.andExpect(view().name("reservation-detail"))
				.andExpect(content().string(containsString("Maria Nikolaou")))
				.andExpect(content().string(containsString("CONFIRMED")));

		mockMvc.perform(get("/reservations/" + id + "/edit"))
				.andExpect(status().isOk())
				.andExpect(view().name("reservation-form"))
				.andExpect(content().string(containsString("High floor")));

		mockMvc.perform(post("/reservations/" + id)
				.param("roomId", doubleRoom.getRoomId().toString())
				.param("checkIn", checkIn.plusDays(1).toString())
				.param("checkOut", checkOut.plusDays(1).toString())
				.param("adults", "2")
				.param("children", "0")
				.param("breakfast", "true")
				.param("parking", "true")
				.param("airportTransfer", "false")
				.param("specialRequests", "Updated request")
				.param("source", "PHONE"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + id));

		mockMvc.perform(post("/reservations/" + id + "/payments")
				.param("amount", "25.00")
				.param("method", "CASH")
				.param("reference", "CASH-25"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + id));

		mockMvc.perform(post("/reservations/" + id + "/cancel")
				.param("reason", "Guest changed travel plans")
				.param("waiveFee", "true")
				.param("refund", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + id));

		assertEquals(ReservationStatus.CANCELLED, reservations.findById(id).orElseThrow().getReservationStatus());
	}

	@Test
	void guestCrudHousekeepingReportExportAndOutboxClearWork() throws Exception {
		mockMvc.perform(post("/guests")
				.param("firstName", "Nikos")
				.param("lastName", "Papadopoulos")
				.param("email", "nikos@example.com")
				.param("phone", "+30 6912345678")
				.param("country", "Greece")
				.param("documentNumber", "GR998877")
				.param("vip", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/guests"));

		Guest nikos = guests.findByGuestEmailIgnoreCase("nikos@example.com").orElseThrow();

		mockMvc.perform(post("/guests/" + nikos.getGuestId())
				.param("firstName", "Nikolaos")
				.param("lastName", "Papadopoulos")
				.param("email", "nikos@example.com")
				.param("phone", "+30 6912345678")
				.param("country", "Greece")
				.param("documentNumber", "GR998877")
				.param("vip", "false"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/guests"));

		assertEquals("Nikolaos", guests.findById(nikos.getGuestId()).orElseThrow().getGuestFirstName());

		Room dirtyRoom = rooms.findByRoomNumber("202").orElseThrow();
		mockMvc.perform(post("/rooms/" + dirtyRoom.getRoomId() + "/clean")
				.param("inspected", "true"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/"));

		assertTrue(rooms.findById(dirtyRoom.getRoomId()).orElseThrow().isRoomClean());

		LocalDate from = LocalDate.now().minusDays(1);
		LocalDate to = LocalDate.now().plusDays(30);

		mockMvc.perform(get("/reports/export")
				.param("from", from.toString())
				.param("to", to.toString())
				.param("format", "CSV"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", containsString("text/csv")))
				.andExpect(header().string("Content-Disposition", containsString("hotel-report.csv")))
				.andExpect(content().string(containsString("code,guest,room,arrival,status,total")));

		mockMvc.perform(get("/reports/export")
				.param("from", from.toString())
				.param("to", to.toString())
				.param("format", "TEXT")
				.param("details", "true"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", containsString("text/plain")))
				.andExpect(header().string("Content-Disposition", containsString("hotel-report.txt")))
				.andExpect(content().string(containsString("HOTEL MANAGEMENT REPORT")));

		mockMvc.perform(post("/outbox/clear"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/outbox"));
	}

	@Test
	void checkInCheckOutAndValidationFlashRedirectsWorkAcrossSplitControllers() throws Exception {
		Guest john = guests.findByGuestEmailIgnoreCase("john@example.com").orElseThrow();
		Room singleRoom = rooms.findByRoomNumber("101").orElseThrow();
		LocalDate today = LocalDate.now();

		mockMvc.perform(post("/reservations")
				.param("guestId", john.getGuestId().toString())
				.param("roomId", singleRoom.getRoomId().toString())
				.param("checkIn", today.toString())
				.param("checkOut", today.plusDays(2).toString())
				.param("adults", "1")
				.param("source", "DIRECT")
				.param("deposit", "30.00")
				.param("paymentMethod", "CARD"))
				.andExpect(status().is3xxRedirection());

		Reservation todayReservation = reservations.findAllByOrderByStayCheckInDateDesc().stream()
				.filter(r -> r.getReservationGuest().getGuestId().equals(john.getGuestId()))
				.findFirst()
				.orElseThrow();
		Long id = todayReservation.getReservationId();

		mockMvc.perform(post("/reservations/" + id + "/check-in")
				.param("actualAdults", "1")
				.param("actualChildren", "0")
				.param("documentNumber", "UK998877")
				.param("roomInspected", "true")
				.param("notes", "On time"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + id))
				.andExpect(flash().attribute("message", "Guest checked in"));

		assertEquals(ReservationStatus.CHECKED_IN, reservations.findById(id).orElseThrow().getReservationStatus());

		mockMvc.perform(post("/reservations/" + id + "/check-out")
				.param("minibar", "12.00")
				.param("damages", "0")
				.param("lateFee", "0")
				.param("paymentMethod", "CARD")
				.param("paymentReference", "CHKOUT-101"))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/reservations/" + id))
				.andExpect(flash().attribute("message", "Guest checked out"));

		assertEquals(ReservationStatus.CHECKED_OUT, reservations.findById(id).orElseThrow().getReservationStatus());

		// Validation error redirects with flash error message
		mockMvc.perform(post("/guests")
				.param("firstName", "A")
				.param("lastName", "B")
				.param("email", "not-an-email")
				.param("country", ""))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/guests/new"))
				.andExpect(flash().attributeExists("error"));
	}
}
