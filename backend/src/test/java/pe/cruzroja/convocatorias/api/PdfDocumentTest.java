package pe.cruzroja.convocatorias.api;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.shared.web.PdfDocument;

class PdfDocumentTest {
    @Test
    void unsupportedCharactersAndMissingLinesDoNotBreakTheDownload() throws Exception {
        var response =
                PdfDocument.download(
                        "caracteres.pdf", "Información", Arrays.asList(null, "", "Niño\t漢字"));
        assertEquals("no-store", response.getHeaders().getCacheControl());
        try (var pdf = Loader.loadPDF(response.getBody())) {
            assertEquals(1, pdf.getNumberOfPages());
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Información"));
            assertTrue(text.contains("Niño ??"));
        }
    }

    @Test
    void paginationRetainsTheLastLineAtThePageBoundary() throws Exception {
        var lines = new ArrayList<>(Collections.nCopies(37, "Detalle"));
        var onePage = PdfDocument.download("una.pdf", "Título", lines);
        try (var pdf = Loader.loadPDF(onePage.getBody())) {
            assertEquals(1, pdf.getNumberOfPages());
        }
        lines.add("Última línea");
        var twoPages = PdfDocument.download("dos.pdf", "Título", lines);
        try (var pdf = Loader.loadPDF(twoPages.getBody())) {
            assertEquals(2, pdf.getNumberOfPages());
            var stripper = new PDFTextStripper();
            stripper.setStartPage(2);
            assertTrue(stripper.getText(pdf).contains("Última línea"));
        }
    }

    @Test
    void downloadIsAReadableMultiPagePdfNotAPrintDialog() throws Exception {
        var lines = new ArrayList<String>();
        for (int i = 0; i < 140; i++)
            lines.add(
                    "Línea "
                            + i
                            + " - Niño, información, programación y devolución. "
                            + "W".repeat(140));
        var response = PdfDocument.download("prueba.pdf", "Programación diaria", lines);
        assertTrue(response.getHeaders().getFirst("Content-Disposition").contains("attachment"));
        try (var pdf = Loader.loadPDF(response.getBody())) {
            assertTrue(pdf.getNumberOfPages() > 1);
            var text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("Programación diaria"));
            assertTrue(text.contains("Línea 139"));
        }
    }
}
