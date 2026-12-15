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

    @ParameterizedTest
    @ValueSource(strings = {"900000001", "+51 999 111 222", "(054) 123-456", "054123"})
    void acceptsRealPhoneFormats(String phone) {
        assertEquals(phone, new AccountsUseCases.Phone(phone).phone());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(
            strings = {
                "phone",
                "../../etc/passwd",
                "999",
                "12345",
                "9991112223334445",
                "99 91 1a",
                "+51+999111222",
                "９９９１１１２２２"
            })
    void rejectsTextThatIsNotAPhoneNumber(String phone) {
        assertThrows(IllegalArgumentException.class, () -> new AccountsUseCases.Phone(phone));
        var validProfile = profile("01234567");
        assertThrows(
                IllegalArgumentException.class,
                () -> new AccountsUseCases.Registration(validProfile, "secreta123", phone));
    }

    private AccountsUseCases.Profile profile(String document) {
        return new AccountsUseCases.Profile(
                "Ana", "Torres", "ana@example.pe", document, "Estudiante");
    }
}
