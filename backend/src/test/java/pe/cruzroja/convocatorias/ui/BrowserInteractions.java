package pe.cruzroja.convocatorias.ui;

import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

final class BrowserInteractions {
    private BrowserInteractions() {}

    /** Localiza y pulsa en la misma espera: React puede reemplazar el nodo entre ambos pasos. */
    static void click(WebDriverWait wait, By locator) {
        wait.until(
                driver -> {
                    try {
                        var element =
                                ExpectedConditions.elementToBeClickable(locator).apply(driver);
                        if (element == null) return false;
                        ((JavascriptExecutor) driver)
                                .executeScript(
                                        "arguments[0].scrollIntoView({block:'center'})", element);
                        element.click();
                        return true;
                    } catch (StaleElementReferenceException replaced) {
                        return false;
                    }
                });
    }
}
