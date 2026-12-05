package pe.cruzroja.convocatorias.shared.web;

import java.io.*;
import java.util.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.font.*;
import org.springframework.http.*;

/** PDF descargable real, sin ventana de impresión ni servicios externos. */
public final class PdfDocument {
    private PdfDocument() {}

    public static ResponseEntity<byte[]> download(
            pe.cruzroja.convocatorias.shared.application.Document document) throws IOException {
        return download(document.filename(), document.title(), document.lines());
    }

    public static ResponseEntity<byte[]> download(String filename, String title, List<String> lines)
            throws IOException {
        try (var document = new PDDocument();
                var output = new ByteArrayOutputStream()) {
            var font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            var all = new ArrayList<String>();
            all.add(title);
            all.add("Cruz Roja - Arequipa");
            all.add(
                    "Generado: "
                            + java.time.LocalDateTime.now(java.time.ZoneId.of("America/Lima"))
                                    .withNano(0));
            all.add("");
            all.addAll(lines);
            var wrapped = new ArrayList<String>();
            for (String line : all) wrapped.addAll(wrap(font, safeText(font, line)));
            for (int start = 0; start < wrapped.size(); start += 41)
                writePage(
                        document,
                        font,
                        wrapped.subList(start, Math.min(start + 41, wrapped.size())));
            document.save(output);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header("Cache-Control", "no-store")
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(filename).build().toString())
                    .body(output.toByteArray());
        }
    }

    private static String safeText(PDFont font, String line) throws IOException {
        String clean = line == null ? "" : line.replaceAll("[\\p{Cntrl}]", " ");
        var safe = new StringBuilder();
        for (char ch : clean.toCharArray()) {
            try {
                font.encode(String.valueOf(ch));
                safe.append(ch);
            } catch (IllegalArgumentException e) {
                safe.append('?');
            }
        }
        return safe.toString();
    }

    private static List<String> wrap(PDFont font, String text) throws IOException {
        var chunks = new ArrayList<String>();
        String remaining = text;
        do {
            int length = fittingLength(font, remaining);
            chunks.add(remaining.substring(0, length));
            remaining = remaining.substring(length).stripLeading();
        } while (!remaining.isEmpty());
        return chunks;
    }

    private static int fittingLength(PDFont font, String text) throws IOException {
        int length = text.length();
        while (length > 0 && font.getStringWidth(text.substring(0, length)) / 1000 * 11 > 510)
            length--;
        if (length < text.length()) {
            int space = text.lastIndexOf(' ', length);
            if (space > 20) return space;
        }
        return length;
    }

    private static void writePage(PDDocument document, PDFont font, List<String> lines)
            throws IOException {
        var page = new PDPage();
        document.addPage(page);
        try (var stream = new PDPageContentStream(document, page)) {
            int y = 740;
            for (String line : lines) {
                stream.setNonStrokingColor(
                        y == 740
                                ? new java.awt.Color(156, 38, 56)
                                : new java.awt.Color(38, 50, 56));
                stream.beginText();
                stream.setFont(font, 11);
                stream.newLineAtOffset(45, y);
                stream.showText(line);
                stream.endText();
                y -= 17;
            }
        }
    }
}
