package pe.cruzroja.convocatorias.ui;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Regresión del soporte Selenium sin necesitar navegador ni servidor. */
class BrowserSupportTest {
    @Test
    void freeSlotUsesTheAuthenticatedClientAcrossAllPages() {
        var screen = spy(new BrowserTest());
        var start = LocalDate.now(ZoneId.of("America/Lima")).plusYears(3).atTime(9, 0);
        var first = Map.of("start_at", start + "-05:00", "end_at", start.plusHours(3) + "-05:00");
        var second =
                Map.of(
                        "start_at",
                        start.plusDays(1) + "-05:00",
                        "end_at",
                        start.plusDays(1).plusHours(3) + "-05:00");
        doReturn(Map.of("data", Map.of("items", List.of(first), "totalPages", 2)))
                .when(screen)
                .request("/callouts?page=0&size=100", "GET", null);
        doReturn(Map.of("data", Map.of("items", List.of(second), "totalPages", 2)))
                .when(screen)
                .request("/callouts?page=1&size=100", "GET", null);

        assertEquals(start.plusDays(2), screen.freeSlot(3));
        verify(screen).request("/callouts?page=0&size=100", "GET", null);
        verify(screen).request("/callouts?page=1&size=100", "GET", null);
    }

    @Test
    void freeSlotRejectsAnErrorBodyInsteadOfParsingItAsADate() {
        var screen = spy(new BrowserTest());
        doReturn(Map.of("data", Map.of("mensaje", "Inicie sesión para continuar.")))
                .when(screen)
                .request("/callouts?page=0&size=100", "GET", null);

        var error = assertThrows(AssertionError.class, () -> screen.freeSlot(3));
        assertTrue(error.getMessage().contains("items"));
    }

    @Test
    void freeSlotPreservesAnAuthenticationFailureFromTheApiClient() {
        var screen = spy(new BrowserTest());
        doThrow(new AssertionError("HTTP 401: falta Bearer"))
                .when(screen)
                .request("/callouts?page=0&size=100", "GET", null);

        var error = assertThrows(AssertionError.class, () -> screen.freeSlot(3));
        assertTrue(error.getMessage().contains("HTTP 401"));
    }
}
