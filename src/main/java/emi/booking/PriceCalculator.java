package emi.booking;

public class PriceCalculator {
    public int total(int nightlyRate, int nights) {
        if (nightlyRate <= 0 || nights <= 0) {
            throw new IllegalArgumentException("Invalid rate or duration");
        }
        if (nights > 30) {
            throw new IllegalArgumentException("Maximum stay exceeded");
        }
        int subtotal = nightlyRate * nights;
        return nights >= 7 ? subtotal * 90 / 100 : subtotal;
    }
}
