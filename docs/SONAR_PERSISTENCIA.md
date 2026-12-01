# Campos JPA y avisos de estado sin uso

Rama: `refactor/jpa-explicit-mappings`.

Los campos señalados en AccountEntity, VolunteerProfileEntity, HourTargetEntity,
AnnouncementEntity y GraduationHistoryEntity son estado persistido. Hibernate
accede a los campos por reflexión: eliminarlos o convertirlos a variables locales
perdería información de cuenta, habilitaciones y auditoría.
NoticeRecipientEntity también se utiliza en los filtros JPQL de destinatarios.

Se especifican las columnas existentes con `@Column(name = ...)`, sin modificar
tablas, migraciones ni visibilidad. No se añaden getters artificiales para “usar”
campos, ni se desactivan reglas. El constructor vacío de la clave anual documenta
su necesidad para JPA.

PersistenceMappingTest protege presencia y metadatos de estos campos.
Las pruebas con PostgreSQL siguen siendo necesarias para validar SQL y persistencia
real; la reflexión por sí sola no las reemplaza.
Un nuevo análisis determinará si el analizador reconoce estos mapeos. Si todavía
señala estado utilizado por Hibernate, revisar como falso positivo con evidencia
del mapeo y las pruebas, no borrar datos de dominio para limpiar un contador.
