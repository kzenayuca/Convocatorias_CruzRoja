package pe.cruzroja.convocatorias.operations.application;

import java.util.List;
import java.util.UUID;

public record CalloutDetails(
        CalloutView callout,
        int totalVolunteers,
        List<CalloutWorkflow.PositionCount> positions,
        boolean canEdit,
        boolean canOperate,
        boolean canViewTeam,
        boolean canUploadPhoto,
        List<String> eligiblePositions,
        OwnEnrollment myEnrollment,
        String contact,
        String coverage,
        String execution) {
    public record OwnEnrollment(UUID id, String status, String position) {}
}
