package gr.uoi.cse.hotel.service;

import gr.uoi.cse.hotel.dto.GuestRequest;
import gr.uoi.cse.hotel.model.Guest;
import gr.uoi.cse.hotel.model.HotelEvent;
import gr.uoi.cse.hotel.model.Room;
import gr.uoi.cse.hotel.model.RoomType;
import gr.uoi.cse.hotel.repository.EventRepository;
import gr.uoi.cse.hotel.repository.GuestRepository;
import gr.uoi.cse.hotel.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class GuestAndRoomServiceTest {

	private GuestRepository guests;
	private RoomRepository rooms;
	private EventRepository events;
	private NotificationService notificationService;
	private GuestService guestService;
	private RoomService roomService;

	@BeforeEach
	void setup() {
		guests = mock(GuestRepository.class);
		rooms = mock(RoomRepository.class);
		events = mock(EventRepository.class);
		AuditService auditService = new AuditService(events);
		notificationService = new NotificationService();
		guestService = new GuestService(guests, auditService, notificationService);
		roomService = new RoomService(rooms, auditService);

		when(guests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(rooms.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
	}

	@Test
	void createsAndUpdatesGuestWithSharedValidation() {
		when(guests.findByGuestEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());

		Guest created = guestService.createGuest(new GuestRequest(
				"  Anna ", " Georgiou ", "NEW@example.com", "+30 6900000099", "Greece", "ID777", true,
				"reception", true));

		assertEquals("Anna", created.getGuestFirstName());
		assertEquals("new@example.com", created.getGuestEmail());
		assertTrue(created.isVipStatus());
		assertEquals(1, notificationService.getOutboxMessages().size());

		created.setGuestId(7L);
		when(guests.findById(7L)).thenReturn(Optional.of(created));
		when(guests.findByGuestEmailIgnoreCase("new@example.com")).thenReturn(Optional.of(created));

		Guest updated = guestService.updateGuest(7L, new GuestRequest(
				"Anna", "Georgiou", "new@example.com", "+30 6900000099", "Greece", "ID888", false,
				"reception", false));
		assertEquals("ID888", updated.getIdentityDocumentNumber());
		assertFalse(updated.isVipStatus());

		Guest otherGuest = new Guest("Other", "Person", "taken@example.com", null, "Greece", null);
		otherGuest.setGuestId(99L);
		when(guests.findByGuestEmailIgnoreCase("taken@example.com")).thenReturn(Optional.of(otherGuest));

		assertThrows(IllegalArgumentException.class, () -> guestService.updateGuest(7L, new GuestRequest(
				"Anna", "Georgiou", "taken@example.com", null, "Greece", null, false, "reception", false)));
	}

	@Test
	void marksRoomCleanOnlyWhenInspected() {
		Room room = new Room("202", RoomType.DOUBLE, 2, new BigDecimal("95"));
		room.markDirty();
		when(rooms.findById(1L)).thenReturn(Optional.of(room));

		assertThrows(IllegalArgumentException.class, () -> roomService.markRoomClean(1L, false, "housekeeping"));
		assertFalse(room.isRoomClean());

		roomService.markRoomClean(1L, true, "housekeeping");
		assertTrue(room.isRoomClean());
		verify(events).save(any(HotelEvent.class));
	}
}
