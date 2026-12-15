package pe.cruzroja.convocatorias.ui;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.*;
import org.openqa.selenium.support.ui.WebDriverWait;

class BrowserInteractionsTest {
    private final WebDriver driver =
            mock(WebDriver.class, withSettings().extraInterfaces(JavascriptExecutor.class));
    private final By locator = By.linkText("Servicio Selenium");
    private final WebDriverWait wait =
            new WebDriverWait(driver, Duration.ofSeconds(1), Duration.ofMillis(1));

    private WebElement clickable() {
        var element = mock(WebElement.class);
        when(element.isDisplayed()).thenReturn(true);
        when(element.isEnabled()).thenReturn(true);
        return element;
    }

    @Test
    void relocatesAnElementReplacedBetweenReadinessAndClick() {
        var old = clickable();
        var replacement = clickable();
        when(driver.findElement(locator)).thenReturn(old, replacement);
        doThrow(new StaleElementReferenceException("React replaced the link")).when(old).click();

        BrowserInteractions.click(wait, locator);

        verify(driver, times(2)).findElement(locator);
        verify(replacement).click();
    }

    @Test
    void doesNotHideOtherClickErrors() {
        var element = clickable();
        when(driver.findElement(locator)).thenReturn(element);
        doThrow(new ElementClickInterceptedException("Overlay")).when(element).click();
        assertThrows(
                ElementClickInterceptedException.class,
                () -> BrowserInteractions.click(wait, locator));
        verify(element).click();
    }

    @Test
    void repeatedReplacementStillFailsAtTheWaitDeadline() {
        var element = clickable();
        when(driver.findElement(locator)).thenReturn(element);
        doThrow(new StaleElementReferenceException("Always replaced")).when(element).click();
        var shortWait = new WebDriverWait(driver, Duration.ofMillis(20), Duration.ofMillis(1));
        assertThrows(TimeoutException.class, () -> BrowserInteractions.click(shortWait, locator));
    }
}
