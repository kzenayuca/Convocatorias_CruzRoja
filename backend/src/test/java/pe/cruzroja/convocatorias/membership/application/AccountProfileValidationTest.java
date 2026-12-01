package pe.cruzroja.convocatorias.membership.application;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AccountProfileValidationTest {
    @Test
    void acceptsExactlyEightAsciiDigitsIncludingLeadingZeroes() {
        var profile = profile("01234567");
        assertEquals("01234567", profile.document());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {"1234567", "123456789", "1234567a", "１２３４５６７８", "١٢٣٤٥٦٧٨", "12345678 "})
    void rejectsInvalidDocumentWithoutBroadeningTheOriginalAsciiContract(String document) {
        assertThrows(IllegalArgumentException.class, () -> profile(document));
    }

    private AccountsUseCases.Profile profile(String document) {
        return new AccountsUseCases.Profile(
                "Ana", "Torres", "ana@example.pe", document, "Estudiante");
    }
}
