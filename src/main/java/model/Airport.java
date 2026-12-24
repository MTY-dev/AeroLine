package model;

/** Class diagram: Airport. */
public class Airport {

    private final String airportCode;
    private final String name;
    private final String city;
    private final String country;

    public Airport(String airportCode, String name, String city, String country) {
        this.airportCode = airportCode;
        this.name = name;
        this.city = city;
        this.country = country;
    }

    public String getAirportCode() { return airportCode; }
    public String getName() { return name; }
    public String getCity() { return city; }
    public String getCountry() { return country; }

    @Override
    public String toString() {
        return city + " (" + airportCode + ")";
    }
}
