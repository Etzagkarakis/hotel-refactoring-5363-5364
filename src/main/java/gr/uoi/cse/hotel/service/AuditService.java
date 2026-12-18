package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.model.HotelEventAction;
import gr.uoi.cse.hotel.model.HotelEventType;
import gr.uoi.cse.hotel.repository.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Records and retrieves operational audit events.
 * Primary reason to change: audit logging requirements or event query rules change.
 */
@Service
@Transactional
public class AuditService {

	private final EventRepository events;

	public AuditService(EventRepository events) {
		this.events = events;
	}

	public void recordEvent(HotelEventType entityType, Long entityId, HotelEventAction action, String actor,
			String details) {
		events.save(new HotelEvent(entityType, entityId, action, actor, details));
	}

	@Transactional(readOnly = true)
	public List<HotelEvent> recentEvents() {
		return events.findTop100ByOrderByOccurredAtDesc();
	}
}
