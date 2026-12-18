package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReportServiceTest {

	private ReservationRepository reservations;
	private EventRepository events;
	private ReportService reportService;

	@BeforeEach
	void setup() {
		reservations = mock(ReservationRepository.class);
		events = mock(EventRepository.class);
		reportService = new ReportService(reservations, new AuditService(events));
	}

	@Test
	void formatsTextAndCsvReportsAndLogsAuditEvent() {
		Guest guest = new Guest("John", "Smith", "john@example.com", "1234567", "UK", "UK123");
		Room room = new Room("201", RoomType.FAMILY, 4, new BigDecimal("150"));

		Reservation r = new Reservation();
		r.setReservationCode("RSV-201");
		r.setReservationGuest(guest);
		r.setReservationRoom(room);
		r.setReservationStatus(ReservationStatus.CONFIRMED);
		r.getStay().setCheckInDate(LocalDate.of(2027, 4, 10));
		r.getStay().setCheckOutDate(LocalDate.of(2027, 4, 13));
		r.getBilling().setTotalReservationAmount(new BigDecimal("450.00"));

		when(reservations.findAllByOrderByStayCheckInDateDesc()).thenReturn(List.of(r));

		String text = reportService.generateManagementReport(
				LocalDate.of(2027, 4, 1), LocalDate.of(2027, 4, 30), false, false, "TEXT");
		assertTrue(text.contains("Reservations: 1"));
		assertTrue(text.contains("Room nights: 3"));
		assertTrue(text.contains("Revenue: EUR 450.00"));
		assertFalse(text.contains("RSV-201 |"));

		String csv = reportService.generateManagementReport(
				LocalDate.of(2027, 4, 1), LocalDate.of(2027, 4, 30), false, true, "CSV");
		assertTrue(csv.startsWith("code,guest,room,arrival,status,total\n"));
		assertTrue(csv.contains("RSV-201,John Smith,201,2027-04-10,CONFIRMED,450.00"));

		verify(events, times(2)).save(any(HotelEvent.class));
	}
}
