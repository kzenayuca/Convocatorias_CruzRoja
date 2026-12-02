package pe.cruzroja.convocatorias.operations.application;

import static pe.cruzroja.convocatorias.shared.domain.Rules.*;

import java.util.Arrays;
import java.util.Objects;

/** Archivo privado; no conserva el nombre ni el tipo MIME proporcionados por el navegador. */
public record EvidenceFile(byte[] bytes, String type) {
    public EvidenceFile {
        bytes = bytes.clone();
    }

    @Override
    public byte[] bytes() {
        return bytes.clone();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof EvidenceFile file
                && Arrays.equals(bytes, file.bytes)
                && Objects.equals(type, file.type);
    }

    @Override
    public int hashCode() {
        return 31 * Arrays.hashCode(bytes) + Objects.hashCode(type);
    }

    @Override
    public String toString() {
        // Do not leak private image contents into application logs.
        return "EvidenceFile[bytesHash=" + Arrays.hashCode(bytes) + ", type=" + type + "]";
    }

    public static EvidenceFile inspect(byte[] bytes, ImageInspector inspector) {
        if (bytes == null) return null;
        valid(
                bytes.length > 0 && bytes.length <= 10 * 1024 * 1024,
                "La evidencia debe ser una imagen JPG/PNG de hasta 10 MB.");
        return new EvidenceFile(bytes, inspector.validate(bytes));
    }
}
