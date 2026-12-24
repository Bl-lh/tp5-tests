package emi.booking;

import java.util.NoSuchElementException;
import java.util.Optional;

public class BookingService {
    private final RoomRepository repository;
    private final PriceCalculator calculator;

    public BookingService(RoomRepository repository,
                          PriceCalculator calculator) {
        this.repository = repository;
        this.calculator = calculator;
    }

    public int quote(long roomId, int nights) {
        Optional<Integer> nightlyRate;
        try {
            nightlyRate = repository.findNightlyRate(roomId);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Service de réservation indisponible", e);
        }

        int rate = nightlyRate
                .orElseThrow(() -> new NoSuchElementException("Room not found"));
        return calculator.total(rate, nights);
    }
}
