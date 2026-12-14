package pe.cruzroja.convocatorias.operations.web;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import pe.cruzroja.convocatorias.operations.application.CalloutDetails;
import pe.cruzroja.convocatorias.operations.application.CalloutWorkflow.PositionCount;

/** Contrato JSON histórico: campos planos snake_case, incluidos los valores nulos. */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record CalloutResponse(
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
        int totalVolunteers,
        int socorristaSlots,
        int graduateSlots,
        int traineeSlots,
        int radioSlots,
        int pilotSlots,
        BigDecimal plannedHours,
        boolean hasPhoto,
        LocalDateTime photoUploadedAt,
        String responsibleName,
        List<PositionCount> positions,
        boolean canEdit,
        boolean canOperate,
        boolean canViewTeam,
        boolean canUploadPhoto,
        List<String> eligiblePositions,
        CalloutDetails.OwnEnrollment myEnrollment,
        String coverage,
        String execution) {
    public static CalloutResponse from(CalloutDetails detail) {
        var c = detail.callout();
        return new CalloutResponse(
                c.id(),
                c.title(),
                c.description(),
                c.startAt(),
                c.endAt(),
                c.deadline(),
                c.location(),
                c.requirements(),
                c.status(),
                c.kind(),
                c.area(),
                detail.contact(),
                c.responsibleId(),
                c.createdBy(),
                c.openedAt(),
                c.closedAt(),
                c.observations(),
                c.serviceCode(),
                c.serviceType(),
                c.serviceCategory(),
                c.codeYear(),
                c.codeSequence(),
                c.codeCreatedAt(),
                detail.totalVolunteers(),
                c.socorristaSlots(),
                c.graduateSlots(),
                c.traineeSlots(),
                c.radioSlots(),
                c.pilotSlots(),
                c.plannedHours(),
                c.hasPhoto(),
                c.photoUploadedAt(),
                c.responsibleName(),
                detail.positions(),
                detail.canEdit(),
                detail.canOperate(),
                detail.canViewTeam(),
                detail.canUploadPhoto(),
                detail.eligiblePositions(),
                detail.myEnrollment(),
                detail.coverage(),
                detail.execution());
    }
}
