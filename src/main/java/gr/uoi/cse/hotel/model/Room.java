package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "rooms")
@Getter
@Setter
@NoArgsConstructor
public class Room {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long roomId;

	@Column(unique = true, nullable = false)
	private String roomNumber;

	@Enumerated(EnumType.STRING)
	private RoomType roomClassification;

	private int roomCapacity;
	private BigDecimal roomBasePrice;
	private boolean active = true;
	private boolean roomClean = true;

	public Room(String roomNumber, RoomType roomClassification, int roomCapacity, BigDecimal roomBasePrice) {
		this.roomNumber = roomNumber;
		this.roomClassification = roomClassification;
		this.roomCapacity = roomCapacity;
		this.roomBasePrice = roomBasePrice;
	}

	public boolean canAccommodate(int totalGuests) {
		return totalGuests <= roomCapacity;
	}

	public void markClean() {
		this.roomClean = true;
	}

	public void markDirty() {
		this.roomClean = false;
	}
}
