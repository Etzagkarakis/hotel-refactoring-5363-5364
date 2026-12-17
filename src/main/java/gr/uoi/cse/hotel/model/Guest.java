package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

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
			String identityDocumentNumber) {
		this.guestFirstName = guestFirstName;
		this.guestLastName = guestLastName;
		this.guestEmail = guestEmail;
		this.guestPhone = guestPhone;
		this.guestCountry = guestCountry;
		this.identityDocumentNumber = identityDocumentNumber;
	}

	public String getGuestFullName() {
		return guestFirstName + " " + guestLastName;
	}

	public void updateProfile(String firstName, String lastName, String email, String phone, String country,
			String documentNumber, boolean vip) {
		this.guestFirstName = firstName.trim();
		this.guestLastName = lastName.trim();
		this.guestEmail = email.trim().toLowerCase();
		this.guestPhone = phone == null || phone.isBlank() ? null : phone.trim();
		this.guestCountry = country.trim();
		this.identityDocumentNumber = documentNumber == null || documentNumber.isBlank() ? null : documentNumber.trim();
		this.vipStatus = vip;
	}

	public void recordCompletedStay(BigDecimal totalSpent) {
		this.numberOfPreviousStays += 1;
		this.loyaltyPoints += totalSpent.intValue() / 10;
	}
}
