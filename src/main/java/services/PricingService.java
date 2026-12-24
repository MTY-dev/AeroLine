package services;

import model.FlightOffer;
import model.ScoredFlight;
import util.DateTimeUtil;
import util.Money;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The "Best value" score used by Compare Flights (SD2) and the Best value sort. */
public class PricingService {

    /**
     * Scores 0-100 from price, duration and departure time. Weights come from the sliders.
     * Price and duration are scaled between the cheapest/fastest and the worst flight in the list.
     */
    public List<ScoredFlight> score(List<FlightOffer> offers, int wPrice, int wDuration, int wTime) {
        double wp = Math.max(0, wPrice);
        double wd = Math.max(0, wDuration);
        double wt = Math.max(0, wTime);
        if (wp + wd + wt == 0) {
            wp = 1;
            wd = 1;
            wt = 1;
        }
        double total = wp + wd + wt;
        double minPrice = offers.stream().mapToDouble(FlightOffer::price).min().orElse(0);
        double maxPrice = offers.stream().mapToDouble(FlightOffer::price).max().orElse(0);
        long minMinutes = offers.stream().mapToLong(o -> o.flight().duration().toMinutes()).min().orElse(0);
        long maxMinutes = offers.stream().mapToLong(o -> o.flight().duration().toMinutes()).max().orElse(0);

        int n = offers.size();
        double[] priceScore = new double[n];
        double[] durationScore = new double[n];
        double[] timeScore = new double[n];
        double[] score = new double[n];
        int best = 0;
        for (int i = 0; i < n; i++) {
            FlightOffer o = offers.get(i);
            priceScore[i] = inverse(o.price(), minPrice, maxPrice);
            durationScore[i] = inverse(o.flight().duration().toMinutes(), minMinutes, maxMinutes);
            timeScore[i] = timeScore(o.flight().getDepartureDateTime().toLocalTime());
            score[i] = (wp * priceScore[i] + wd * durationScore[i] + wt * timeScore[i]) / total * 100;
            if (score[i] > score[best]) {
                best = i;
            }
        }

        record Strength(double weight, String text) {
        }
        List<Strength> strengths = new ArrayList<>();
        FlightOffer winner = offers.get(best);
        if (wp > 0 && maxPrice > minPrice && priceScore[best] >= 0.99) {
            strengths.add(new Strength(wp, "it has the lowest price (" + Money.format(winner.price()) + ")"));
        }
        if (wd > 0 && maxMinutes > minMinutes && durationScore[best] >= 0.99) {
            strengths.add(new Strength(wd, "it is the fastest (" + DateTimeUtil.duration(winner.flight().duration()) + ")"));
        }
        if (wt > 0 && timeScore[best] >= 0.99) {
            strengths.add(new Strength(wt, "it leaves at a convenient time ("
                    + DateTimeUtil.time(winner.flight().getDepartureDateTime()) + ")"));
        }
        strengths.sort(Comparator.comparingDouble(Strength::weight).reversed());
        String reason = strengths.isEmpty()
                ? "It has the best overall balance of price, duration and departure time."
                : "Best value because " + strengths.get(0).text()
                + (strengths.size() > 1 ? " and " + strengths.get(1).text() : "") + ".";

        List<ScoredFlight> result = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            result.add(new ScoredFlight(offers.get(i), Math.round(score[i] * 10.0) / 10.0, i == best,
                    i == best ? reason : ""));
        }
        return result;
    }

    /** 1 for the lowest value, 0 for the highest; 1 for everyone when all values are equal. */
    private static double inverse(double value, double min, double max) {
        return max == min ? 1.0 : (max - value) / (max - min);
    }

    /** Night departures are less convenient than daytime ones. */
    private static double timeScore(LocalTime t) {
        int hour = t.getHour();
        if (hour >= 7 && hour <= 20) {
            return 1.0;
        }
        return (hour == 6 || hour == 21 || hour == 22) ? 0.6 : 0.2;
    }
}
