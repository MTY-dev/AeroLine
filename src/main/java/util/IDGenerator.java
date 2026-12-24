package util;

import persistence.IdCounterPersistenceHandler;

/**
 * The only place that makes unique IDs (promo codes come from PromoCodeGenerator).
 * Every method must run inside the caller's transaction so the counter and the new row commit together.
 */
public final class IDGenerator {

    private static final IdCounterPersistenceHandler COUNTERS = new IdCounterPersistenceHandler();
    private static final int FIRST_FLIGHT_NUMBER = 100;

    private IDGenerator() {
    }

    public static String nextPassengerId() { return format("PAS", COUNTERS.next("PASSENGER", 1)); }
    public static String nextAdminId() { return format("ADM", COUNTERS.next("ADMIN", 1)); }
    public static String nextManagerId() { return format("FOM", COUNTERS.next("MANAGER", 1)); }
    public static String nextReservationId() { return format("RES", COUNTERS.next("RESERVATION", 1)); }
    public static String nextTransactionId() { return format("TXN", COUNTERS.next("TRANSACTION", 1)); }
    public static String nextWaitlistId() { return format("WL", COUNTERS.next("WAITLIST", 1)); }
    public static String nextComplaintId() { return format("CMP", COUNTERS.next("COMPLAINT", 1)); }
    public static String nextNotificationId() { return format("NTF", COUNTERS.next("NOTIFICATION", 1)); }

    /** A wallet has the same ID as its passenger, so it needs no counter. */
    public static String walletIdFor(String passengerId) {
        return passengerId;
    }

    /** Airline code plus a counter kept per airline, for example PK313. */
    public static String nextFlightNumber(String airlineCode) {
        String code = airlineCode.trim().toUpperCase();
        return code + COUNTERS.next("FLIGHT_" + code, FIRST_FLIGHT_NUMBER);
    }

    private static String format(String prefix, int number) {
        return String.format("%s-%06d", prefix, number);
    }
}
