package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;

import java.math.BigDecimal;

@Entity
@Table(name = "rooms")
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
	private boolean isRoomClean = true;

	public Room() {

	}

	public Room(String roomNumber, RoomType roomClassification, int roomCapacity, BigDecimal roomBasePrice) {
		this.roomNumber = roomNumber;
		this.roomClassification = roomClassification;
		this.roomCapacity = roomCapacity;
		this.roomBasePrice = roomBasePrice;

	}

	public Long getRoomId() {
		return roomId;

	}

	public String getRoomNumber() {
		return roomNumber;

	}

	public void setRoomNumber(String v) {
		roomNumber = v;

	}

	public RoomType getRoomClassification() {
		return roomClassification;

	}

	public void setRoomClassification(RoomType v) {
		roomClassification = v;

	}

	public int getRoomCapacity() {
		return roomCapacity;

	}

	public void setRoomCapacity(int v) {
		roomCapacity = v;

	}

	public BigDecimal getRoomBasePrice() {
		return roomBasePrice;

	}

	public void setRoomBasePrice(BigDecimal v) {
		roomBasePrice = v;

	}

	public boolean isActive() {
		return active;

	}

	public void setActive(boolean v) {
		active = v;

	}

	public boolean isRoomClean() {
		return isRoomClean;

	}

	public void setRoomClean(boolean v) {
		isRoomClean = v;

	}

}
