package gr.uoi.cse.hotel.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class GuestRequest {

	private String firstName;
	private String lastName;
	private String email;
	private String phone;
	private String country;
	private String documentNumber;
	private boolean vip;
	private String actor = "reception";
	private boolean sendNotification = true;

	public void setSendWelcome(boolean sendWelcome) {
		this.sendNotification = sendWelcome;
	}

	public void setSendNotice(boolean sendNotice) {
		this.sendNotification = sendNotice;
	}
}
