package emi.booking;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DemoEchecTest {

    @Test
    void shouldFailOnPurpose() {
        // Montant volontairement faux : le resultat correct est 630.
        assertEquals(999, new PriceCalculator().total(100, 7));
    }
}