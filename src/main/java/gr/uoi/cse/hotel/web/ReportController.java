package gr.uoi.cse.hotel.web;

import gr.uoi.cse.hotel.dto.ReportRequest;
import gr.uoi.cse.hotel.service.ReportService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Handles management report page rendering and report file downloads.
 * Primary reason to change: report download headers, supported export MIME types, or report routes change.
 */
@Controller
@RequestMapping("/reports")
public class ReportController {

	private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv");

	private final ReportService reportService;

	public ReportController(ReportService reportService) {
		this.reportService = reportService;
	}

	@GetMapping
	public String showReportsPage() {
		return "reports";
	}

	@GetMapping("/export")
	public ResponseEntity<String> exportReport(@ModelAttribute ReportRequest request) {
		String data = reportService.generateManagementReport(request);
		boolean isCsv = "CSV".equalsIgnoreCase(request.getFormat());
		String filename = "hotel-report." + (isCsv ? "csv" : "txt");
		MediaType contentType = isCsv ? CSV_MEDIA_TYPE : MediaType.TEXT_PLAIN;

		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(filename).build().toString())
				.contentType(contentType)
				.body(data);
	}
}
