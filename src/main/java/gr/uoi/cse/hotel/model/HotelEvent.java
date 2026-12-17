package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "hotel_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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

	public HotelEvent(HotelEventType entityType, Long entityId, HotelEventAction action, String actor, String details) {
		this.entityType = entityType;
		this.entityId = entityId;
		this.action = action;
		this.actor = actor;
		this.details = details;
	}

	@PrePersist
	protected void onCreate() {
		if (this.occurredAt == null) {
			this.occurredAt = LocalDateTime.now();
		}
	}
}
