package gr.uoi.cse.hotel.model;

import jakarta.persistence.Embeddable;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Embeddable
@Getter
@Setter
public class AuditTimestamps {

	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
}
