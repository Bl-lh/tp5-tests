package emi.booking;

import java.util.Optional;

public interface RoomRepository {
    Optional<Integer> findNightlyRate(long roomId);
}
