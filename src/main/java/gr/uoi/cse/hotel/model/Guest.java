package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "guests")
@Getter
@Setter
@NoArgsConstructor
public class Guest {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long guestId;

	private String guestFirstName;
	private String guestLastName;
	@Column(unique = true)
	private String guestEmail;
	private String guestPhone;
	private String guestCountry;

	private String identityDocumentNumber;
	private boolean vipStatus;
	private int numberOfPreviousStays;
	private int loyaltyPoints;

	public Guest(String guestFirstName, String guestLastName, String guestEmail, String guestPhone, String guestCountry,
			String identiyDocumentNumber) {
		this.guestFirstName = guestFirstName;
		this.guestLastName = guestLastName;
		this.guestEmail = guestEmail;
		this.guestPhone = guestPhone;
		this.guestCountry = guestCountry;
		this.identityDocumentNumber = identiyDocumentNumber;
	}

	public String getGuestFullName() {
		return guestFirstName + " " + guestLastName;
	}
}