package pe.cruzroja.convocatorias.operations.application;

/** Capacidades de persistencia para componer los colaboradores de convocatorias. */
public record CalloutServicePorts(
        CalloutReadRepository reads,
        CalloutCommandRepository commands,
        CalloutEligibilityRepository eligibility,
        ServiceCodeRepository codes,
        CalloutPhotoRepository photos) {}
