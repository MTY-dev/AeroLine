package services;

import java.time.LocalDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Seat hold length and the background sweeper that frees expired holds and unpaid reservations. */
public final class SeatHoldService {

    public static final int HOLD_MINUTES = 10;

    private static ScheduledExecutorService scheduler;

    private SeatHoldService() {
    }

    public static LocalDateTime newExpiry() {
        return LocalDateTime.now().plusMinutes(HOLD_MINUTES);
    }

    /** Runs the task now and then every minute. Exceptions are logged so the schedule never stops. */
    public static synchronized void startSweeper(Runnable task) {
        stopSweeper();
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "seat-hold-sweeper");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                System.err.println("Seat hold sweep failed: " + e.getMessage());
            }
        }, 0, 1, TimeUnit.MINUTES);
    }

    public static synchronized void stopSweeper() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }
}
