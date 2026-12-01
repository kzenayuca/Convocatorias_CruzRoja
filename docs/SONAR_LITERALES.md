# Literales y validación: cuentas, proyecciones y materiales

Rama: `refactor/membership-materials-literals`.

Se extraen constantes locales con significado de notificación, columna SQL y
etiqueta de presentación, sin crear un contenedor global de constantes ni mezclar
capas. Se conservan las cadenas de API y persistencia.

La validación del DNI usa `\\d{8}` sin activar clases Unicode; se comprueban
longitud, caracteres no numéricos, espacios y dígitos no ASCII, además de ceros
iniciales. No se amplía el contrato por obedecer mecánicamente una sugerencia regex.

Esto cubre los literales señalados en AccountsUseCases, JdbcVolunteerRepository
y MaterialsUseCases. Los muchos literales y el constructor de AttendanceUseCases
pertenecen a otra refactorización más amplia; no se ocultan agrupando todos sus
colaboradores en un “objeto bolsa” únicamente para cumplir el umbral de parámetros.
