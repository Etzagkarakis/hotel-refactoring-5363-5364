package gr.uoi.cse.hotel.model;

public class ReservationExtras {
    private boolean includesBreakfast;
	private boolean includesParking;
	private boolean includesAirportTransfare;
	private String specialRequests;


    public boolean isIncludesBreakfast() {
		return includesBreakfast;

	}

	public void setIncludesBreakfast(boolean v) {
		includesBreakfast = v;

	}

	public boolean isIncludesParking() {
		return includesParking;

	}

	public void setIncludesParking(boolean v) {
		includesParking = v;

	}

	public boolean isIncludesAirportTransfare() {
		return includesAirportTransfare;

	}

	public void setIncludesAirportTransfare(boolean v) {
		includesAirportTransfare = v;

	}

	public String getSpecialRequests() {
		return specialRequests;

	}

	public void setSpecialRequests(String v) {
		specialRequests = v;

	}
    
}
