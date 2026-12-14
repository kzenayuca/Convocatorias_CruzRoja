package pe.cruzroja.convocatorias.operations.application;

import java.util.*;

/** Contrato compuesto solo para adaptadores y construcción manual de la aplicación. */
public interface CalloutRepository
        extends CalloutReadRepository,
                CalloutCommandRepository,
                CalloutEligibilityRepository,
                ServiceCodeRepository,
                CalloutResponsibleRepository,
                CalloutPhotoRepository {
    record TeamPhoto(byte[] bytes, String type) {
        public TeamPhoto {
            bytes = bytes.clone();
        }

        @Override
        public byte[] bytes() {
            return bytes.clone();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof TeamPhoto photo
                    && Arrays.equals(bytes, photo.bytes)
                    && Objects.equals(type, photo.type);
        }

        @Override
        public int hashCode() {
            return 31 * Arrays.hashCode(bytes) + Objects.hashCode(type);
        }

        @Override
        public String toString() {
            return "TeamPhoto[bytesHash=" + Arrays.hashCode(bytes) + ", type=" + type + "]";
        }
    }
}
