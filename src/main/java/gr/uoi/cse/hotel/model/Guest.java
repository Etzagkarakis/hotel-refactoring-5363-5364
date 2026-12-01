package gr.uoi.cse.hotel.model;

import jakarta.persistence.*;

@Entity
@Table(name = "guests")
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

	private String identiyDocumentNumber;
	private boolean vipStatus;
	private int numberOfPreviousStays;
	private int loyaltyPoints;

	public Guest() {

	}

	public Guest(String guestFirstName, String guestLastName, String guestEmail, String guestPhone, String guestCountry, String identiyDocumentNumber) {
		this.guestFirstName = guestFirstName;
		this.guestLastName = guestLastName;
		this.guestEmail = guestEmail;
		this.guestPhone = guestPhone;
		this.guestCountry = guestCountry;
		this.identiyDocumentNumber = identiyDocumentNumber;
	}

	public Long getGuestId() {
		return guestId;

	}

	public String getGuestFirstName() {
		return guestFirstName;

	}

	public void setGuestFirstName(String v) {
		guestFirstName = v;

	}

	public String getGuestLastName() {
		return guestLastName;

	}

	public void setGuestLastName(String v) {
		guestLastName = v;

	}

	public String getGuestEmail() {
		return guestEmail;

	}

	public void setGuestEmail(String v) {
		guestEmail = v;

	}

	public String getGuestPhone() {
		return guestPhone;

	}

	public void setGuestPhone(String v) {
		guestPhone = v;

	}

	public String getGuestCountry() {
		return guestCountry;

	}

	public void setGuestCountry(String v) {
		guestCountry = v;

	}

	public String getIdentiyDocumentNumber() {
		return identiyDocumentNumber;

	}

	public void setIdentiyDocumentNumber(String v) {
		identiyDocumentNumber = v;

	}

	public boolean isVipStatus() {
		return vipStatus;

	}

	public void setVipStatus(boolean v) {
		vipStatus = v;

	}

	public int getNumberOfPreviousStays() {
		return numberOfPreviousStays;

	}

	public void setNumberOfPreviousStays(int v) {
		numberOfPreviousStays = v;

	}

	public int getLoyaltyPoints() {
		return loyaltyPoints;

	}

	public void setLoyaltyPoints(int v) {
		loyaltyPoints = v;

	}

	public String getGuestFullName() {
		return guestFirstName + " " + guestLastName;

	}

}
