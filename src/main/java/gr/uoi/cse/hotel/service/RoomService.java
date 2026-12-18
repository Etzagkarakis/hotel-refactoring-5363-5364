package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.model.HotelEventAction;
import gr.uoi.cse.hotel.model.HotelEventType;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Manages room inventory lookups and housekeeping cleanliness operations.
 * Primary reason to change: room inventory queries or housekeeping inspection workflows change.
 */
@Service
@Transactional
public class RoomService {

	private final RoomRepository rooms;
	private final AuditService auditService;

	public RoomService(RoomRepository rooms, AuditService auditService) {
		this.rooms = rooms;
		this.auditService = auditService;
	}

	@Transactional(readOnly = true)
	public Room getRoom(Long id) {
		return rooms.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("Room not found"));
	}

	@Transactional(readOnly = true)
	public List<Room> allRooms() {
		return rooms.findAll();
	}

	@Transactional(readOnly = true)
	public List<Room> activeRooms() {
		return rooms.findByActiveTrueOrderByRoomNumber();
	}

	public void markRoomClean(Long id, boolean inspected, String employee) {
		Room room = getRoom(id);
		if (!inspected) {
			throw new IllegalArgumentException("Room inspection is required");
		}
		room.markClean();
		rooms.save(room);
		auditService.recordEvent(HotelEventType.ROOM, id, HotelEventAction.CLEANED, employee,
				"room=" + room.getRoomNumber());
	}

	public Room saveRoom(Room room) {
		return rooms.save(room);
	}
}
