package emi.booking;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PriceCalculatorTest {

    @ParameterizedTest
    @CsvSource({
            "100, 6, 600",
            "100, 7, 630",
            "100, 8, 720",
            "101, 7, 636",
            "100, 30, 2700"
    })
    void shouldCalculateTotal(int rate, int nights, int expected) {
        // Arrange
        PriceCalculator calculator = new PriceCalculator();

        // Act
        int result = calculator.total(rate, nights);

        // Assert
        assertEquals(expected, result);
    }

    @ParameterizedTest
    @CsvSource({
            "0, 5",
            "-10, 5",
            "100, 0",
            "100, -3",
            "0, 0",
            "-50, -2"
    })
    void shouldThrowIllegalArgumentExceptionForInvalidInputs(int rate, int nights) {
        // Arrange
        PriceCalculator calculator = new PriceCalculator();

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> calculator.total(rate, nights));
    }

    @ParameterizedTest
    @CsvSource({
            "100, 31",
            "100, 40"
    })
    void shouldThrowIllegalArgumentExceptionWhenStayExceedsMaximum(int rate, int nights) {
        // Arrange
        PriceCalculator calculator = new PriceCalculator();

        // Act
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> calculator.total(rate, nights)
        );

        // Assert
        assertEquals("Maximum stay exceeded", exception.getMessage());
    }
}
