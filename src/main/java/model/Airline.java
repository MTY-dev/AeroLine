package model;

/** Class diagram: Airline. */
public class Airline {

    private final int airlineId;
    private final String name;
    private final String code;

    public Airline(int airlineId, String name, String code) {
        this.airlineId = airlineId;
        this.name = name;
        this.code = code;
    }

    public int getAirlineId() { return airlineId; }
    public String getName() { return name; }
    public String getCode() { return code; }

    @Override
    public String toString() {
        return name + " (" + code + ")";
    }
}
