package pe.cruzroja.convocatorias.architecture;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.lang.reflect.Modifier;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pe.cruzroja.convocatorias.administration.infrastructure.persistence.HourTargetEntity;
import pe.cruzroja.convocatorias.communications.infrastructure.persistence.AnnouncementEntity;
import pe.cruzroja.convocatorias.communications.infrastructure.persistence.NoticeRecipientEntity;
import pe.cruzroja.convocatorias.membership.infrastructure.persistence.AccountEntity;
import pe.cruzroja.convocatorias.membership.infrastructure.persistence.GraduationHistoryEntity;
import pe.cruzroja.convocatorias.membership.infrastructure.persistence.VolunteerProfileEntity;

/** Guard against deleting mapped state merely because Java code has no direct read. */
class PersistenceMappingTest {
    @Test
    void auditFieldsRemainMappedToTheirExistingColumns() throws Exception {
        assertColumns(
                HourTargetEntity.class,
                Map.of("updatedBy", "updated_by", "updatedAt", "updated_at"));
        assertColumns(
                AnnouncementEntity.class,
                Map.of("publishedBy", "published_by", "publishedAt", "published_at"));
        assertColumns(
                GraduationHistoryEntity.class,
                Map.of(
                        "userId",
                        "user_id",
                        "approvedBy",
                        "approved_by",
                        "approvedAt",
                        "approved_at"));
    }

    @Test
    void accountAndProfileStateMustRemainPersistent() throws Exception {
        assertColumns(
                AccountEntity.class,
                Map.of(
                        "name", "name",
                        "surnames", "surnames",
                        "email", "email",
                        "passwordHash", "password_hash",
                        "role", "role",
                        "graduated", "graduated",
                        "status", "status",
                        "occupation", "occupation"));
        assertColumns(
                VolunteerProfileEntity.class,
                Map.of(
                        "document", "document",
                        "phone", "phone",
                        "trainingLevel", "training_level",
                        "radioQualified", "radio_qualified",
                        "pilotQualified", "pilot_qualified"));
    }

    @Test
    void jpqlRecipientFiltersRemainMapped() throws Exception {
        assertColumns(NoticeRecipientEntity.class, Map.of("role", "role", "status", "status"));
    }

    private void assertColumns(Class<?> entity, Map<String, String> mappings) throws Exception {
        assertTrue(entity.isAnnotationPresent(Entity.class));
        assertTrue(
                java.util.Arrays.stream(entity.getDeclaredFields())
                        .anyMatch(field -> field.isAnnotationPresent(Id.class)),
                "Field access requires an identifier mapped on a field");
        for (var mapping : mappings.entrySet()) {
            var field = entity.getDeclaredField(mapping.getKey());
            assertFalse(Modifier.isTransient(field.getModifiers()));
            var column = field.getAnnotation(Column.class);
            assertNotNull(column, mapping.getKey());
            assertEquals(mapping.getValue(), column.name());
        }
    }
}
