# Mantenimiento y presentación de convocatorias

Rama: `refactor/service-lifecycle-presentation`. Relacionado con la issue #57
(presentación); no se cierra automáticamente.

- `ServiceMaintenance.refresh` delega fases: cancelación, expiración, ausencias,
  cierre de asistencia y preparación mensual. Ya no concentra bucles anidados
  ni varios `continue` en el mismo recorrido.
- Se preserva el orden: bloqueo, consulta de cierre mensual, sincronización,
  cancelación antes de mutaciones, lectura de pendientes, ausencias y cierre.
  No se cambia la regla de siete días ni la aprobación mensual.
- `CalloutPresentation` separa elegibilidad, inscripción propia, privacidad de
  contacto y estado de ejecución. Se eliminan ternarios anidados conservando
  precedencia: cancelado, finalizado, en curso y programado.
- Se renombra la lista a `AVAILABLE_POSITIONS`, sin colisión conceptual con
  el método `positions`. Los valores de API/BD no cambian.

Las nuevas pruebas cubren orden, permisos/contacto, precedencia y límites temporales.
El mantenimiento sigue siendo una coordinación transaccional: no se reparte en
objetos arbitrarios solo para reducir números. Los refactorings mayores de
asistencia, reportes, DTO y N+1 requieren sus propios contratos y mediciones.
