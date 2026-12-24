package emi.booking;

import org.junit.jupiter.api.Test;

import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookingServiceTest {

    @Test
    void shouldCalculateQuoteForExistingRoom() {
        // Arrange
        RoomRepository repository = mock(RoomRepository.class);
        when(repository.findNightlyRate(42L)).thenReturn(Optional.of(100));
        BookingService service = new BookingService(repository, new PriceCalculator());

        // Act
        int result = service.quote(42L, 7);

        // Assert
        assertEquals(630, result);
        verify(repository).findNightlyRate(42L);
    }

    @Test
    void shouldThrowNoSuchElementExceptionWhenRoomDoesNotExist() {
        // Arrange
        RoomRepository repository = mock(RoomRepository.class);
        when(repository.findNightlyRate(42L)).thenReturn(Optional.empty());
        BookingService service = new BookingService(repository, new PriceCalculator());

        // Act & Assert
        assertThrows(NoSuchElementException.class, () -> service.quote(42L, 7));
        verify(repository).findNightlyRate(42L);
    }

    @Test
    void shouldThrowIllegalStateExceptionWhenRepositoryFails() {
        // Arrange
        RoomRepository repository = mock(RoomRepository.class);
        when(repository.findNightlyRate(42L))
                .thenThrow(new IllegalStateException("Database unavailable"));
        BookingService service = new BookingService(repository, new PriceCalculator());

        // Act
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> service.quote(42L, 7)
        );

        // Assert
        assertEquals("Service de réservation indisponible", exception.getMessage());
        verify(repository).findNightlyRate(42L);
    }
}
