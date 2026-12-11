package gr.uoi.cse.hotel.model;

import java.time.LocalDateTime;

public class AuditTimestamps {
    private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
    public LocalDateTime getCreatedAt() {
		return createdAt;

	}

	public void setCreatedAt(LocalDateTime v) {
		createdAt = v;

	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;

	}

	public void setUpdatedAt(LocalDateTime v) {
		updatedAt = v;

	}
    
}
