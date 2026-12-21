package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.model.*;
import gr.uoi.cse.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Aggregates reservation KPIs and formats management reports in TEXT or CSV format.
 * Primary reason to change: management requests new report formats, columns, or summary metrics.
 */
@Service
@Transactional
public class ReportService {

	private static final String REPORT_ACTOR = "manager";

	private final ReservationRepository reservations;
	private final AuditService auditService;

	public ReportService(ReservationRepository reservations, AuditService auditService) {
		this.reservations = reservations;
		this.auditService = auditService;
	}

	public String generateManagementReport(ReportRequest request) {
		validateReportPeriod(request.getFrom(), request.getTo());

		ReportFormat reportFormat = "CSV".equalsIgnoreCase(request.getFormat())
				? ReportFormat.CSV
				: ReportFormat.TEXT;
		List<Reservation> matching = findReservationsInPeriod(
				request.getFrom(), request.getTo(), request.isIncludeCancelled());

		String output = (reportFormat == ReportFormat.CSV)
				? formatAsCsv(matching)
				: formatAsText(request.getFrom(), request.getTo(), matching, request.isDetails());

		auditService.recordEvent(HotelEventType.REPORT, null, HotelEventAction.GENERATED, REPORT_ACTOR,
				"period=" + request.getFrom() + "/" + request.getTo() + ", rows=" + matching.size());
		return output;
	}

	private void validateReportPeriod(LocalDate from, LocalDate to) {
		if (from == null || to == null || to.isBefore(from)) {
			throw new IllegalArgumentException("Invalid report dates");
		}
	}

	private List<Reservation> findReservationsInPeriod(LocalDate from, LocalDate to, boolean includeCancelled) {
		return reservations.findAllByOrderByStayCheckInDateDesc().stream()
				.filter(r -> !r.getStay().getCheckInDate().isBefore(from)
						&& !r.getStay().getCheckInDate().isAfter(to))
				.filter(r -> includeCancelled || r.getReservationStatus() != ReservationStatus.CANCELLED)
				.toList();
	}

	private BigDecimal calculateActiveRevenue(List<Reservation> rows) {
		return rows.stream()
				.filter(r -> r.getReservationStatus() != ReservationStatus.CANCELLED)
				.map(r -> r.getBilling().getTotalReservationAmount())
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private long calculateTotalRoomNights(List<Reservation> rows) {
		return rows.stream()
				.mapToLong(r -> r.getStay().getNights())
				.sum();
	}

	private String formatAsCsv(List<Reservation> rows) {
		StringBuilder csv = new StringBuilder("code,guest,room,arrival,status,total\n");
		for (Reservation r : rows) {
			csv.append(r.getReservationCode()).append(',')
					.append(r.getReservationGuest().getGuestFullName()).append(',')
					.append(r.getReservationRoom().getRoomNumber()).append(',')
					.append(r.getStay().getCheckInDate()).append(',')
					.append(r.getReservationStatus()).append(',')
					.append(r.getBilling().getTotalReservationAmount()).append('\n');
		}
		return csv.toString();
	}

	private String formatAsText(LocalDate from, LocalDate to, List<Reservation> rows, boolean includeDetails) {
		BigDecimal revenue = calculateActiveRevenue(rows);
		long nights = calculateTotalRoomNights(rows);

		StringBuilder text = new StringBuilder();
		text.append("HOTEL MANAGEMENT REPORT\nPeriod: ").append(from).append(" - ").append(to)
				.append("\nReservations: ").append(rows.size())
				.append("\nRoom nights: ").append(nights)
				.append("\nRevenue: EUR ").append(revenue).append('\n');

		if (includeDetails) {
			for (Reservation r : rows) {
				text.append(r.getReservationCode()).append(" | ")
						.append(r.getReservationGuest().getGuestFullName()).append(" | room ")
						.append(r.getReservationRoom().getRoomNumber()).append(" | ")
						.append(r.getReservationStatus()).append(" | EUR ")
						.append(r.getBilling().getTotalReservationAmount()).append('\n');
			}
		}
		return text.toString();
	}
}
