package pe.cruzroja.convocatorias.operations.application;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/** Proyección de persistencia sin detalles de JDBC ni nombres de columnas en los consumidores. */
public record CalloutView(
        UUID id,
        String title,
        String description,
        LocalDateTime startAt,
        LocalDateTime endAt,
        LocalDateTime deadline,
        String location,
        String requirements,
        String status,
        String kind,
        String area,
        String contact,
        UUID responsibleId,
        UUID createdBy,
        LocalDateTime openedAt,
        LocalDateTime closedAt,
        String observations,
        String serviceCode,
        String serviceType,
        String serviceCategory,
        Integer codeYear,
        Integer codeSequence,
        LocalDateTime codeCreatedAt,
        Integer totalVolunteers,
        int socorristaSlots,
        int graduateSlots,
        int traineeSlots,
        int radioSlots,
        int pilotSlots,
        BigDecimal plannedHours,
        boolean hasPhoto,
        LocalDateTime photoUploadedAt,
        String responsibleName) {}
