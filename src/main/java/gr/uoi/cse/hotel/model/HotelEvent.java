package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Entity
@Table(name = "hotel_events")
@Getter
@NoArgsConstructor
public class HotelEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long hotelEventId;

	@Enumerated(EnumType.STRING)
	private HotelEventType entityType;

	private Long entityId;

	@Enumerated(EnumType.STRING)
	private HotelEventAction action;

	private String actor;

	@Column(length = 2000)
	private String details;

	@Column(updatable = false)
	private LocalDateTime occurredAt;

	public HotelEvent(HotelEventType t, Long i, HotelEventAction a, String by, String d) {
		entityType = t;
		entityId = i;
		action = a;
		actor = by;
		details = d;
	}

	@PrePersist
	protected void onCreate() {
		if (this.occurredAt == null) {
			this.occurredAt = LocalDateTime.now();
		}
	}
}