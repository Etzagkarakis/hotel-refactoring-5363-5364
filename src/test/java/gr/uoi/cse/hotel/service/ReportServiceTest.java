package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.ReportRequest;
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
	void rejectsReversedReportPeriod() {
		ReportRequest invalid = new ReportRequest(LocalDate.of(2027, 2, 2), LocalDate.of(2027, 2, 1),
				false, true, "TEXT");
		assertThrows(IllegalArgumentException.class, () -> reportService.generateManagementReport(invalid));
	}

	@Test
	void formatsTextAndCsvReportsAndExcludesCancelledRevenue() {
		Guest guest = new Guest("John", "Smith", "john@example.com", "1234567", "UK", "UK123");
		Room room = new Room("201", RoomType.FAMILY, 4, new BigDecimal("150"));

		Reservation active = new Reservation();
		active.setReservationCode("RSV-201");
		active.setReservationGuest(guest);
		active.setReservationRoom(room);
		active.setReservationStatus(ReservationStatus.CONFIRMED);
		active.getStay().setCheckInDate(LocalDate.of(2027, 4, 10));
		active.getStay().setCheckOutDate(LocalDate.of(2027, 4, 13));
		active.getBilling().setTotalReservationAmount(new BigDecimal("450.00"));

		Reservation cancelled = new Reservation();
		cancelled.setReservationCode("RSV-CANC");
		cancelled.setReservationGuest(guest);
		cancelled.setReservationRoom(room);
		cancelled.setReservationStatus(ReservationStatus.CANCELLED);
		cancelled.getStay().setCheckInDate(LocalDate.of(2027, 4, 15));
		cancelled.getStay().setCheckOutDate(LocalDate.of(2027, 4, 17));
		cancelled.getBilling().setTotalReservationAmount(new BigDecimal("300.00"));

		when(reservations.findAllByOrderByStayCheckInDateDesc()).thenReturn(List.of(active, cancelled));

		String textWithCancelled = reportService.generateManagementReport(
				new ReportRequest(LocalDate.of(2027, 4, 1), LocalDate.of(2027, 4, 30), true, false, "TEXT"));
		assertTrue(textWithCancelled.contains("Reservations: 2"));
		assertTrue(textWithCancelled.contains("Room nights: 5"));
		assertTrue(textWithCancelled.contains("Revenue: EUR 450.00"));
		assertFalse(textWithCancelled.contains("RSV-201 |"));

		String csvActiveOnly = reportService.generateManagementReport(
				new ReportRequest(LocalDate.of(2027, 4, 1), LocalDate.of(2027, 4, 30), false, true, "CSV"));
		assertTrue(csvActiveOnly.startsWith("code,guest,room,arrival,status,total\n"));
		assertTrue(csvActiveOnly.contains("RSV-201,John Smith,201,2027-04-10,CONFIRMED,450.00"));
		assertFalse(csvActiveOnly.contains("RSV-CANC"));

		verify(events, times(2)).save(any(HotelEvent.class));
	}
}
