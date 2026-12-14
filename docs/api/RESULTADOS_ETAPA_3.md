# Resultados · Etapa 3 (Postman)

## Estado de entrega

Se implementaron **60 escenarios** en cuatro colecciones y diez features:

- Membresía: 15.
- Administración: 9.
- Operaciones: 30.
- Comunicaciones: 6.

Incluyen los cinco escenarios originales migrados a JWT y los siete pendientes del informe,
además de cobertura de las features que estaban vacías.
La [matriz BDD](jwt/ESCENARIOS_BDD.md) identifica cada caso.

**Los 60 escenarios están pendientes de ejecución contra el backend real.**
No se dispone de una base exclusiva de pruebas configurada y Docker no está disponible en esta
distribución WSL. No se inició un backend contra datos desconocidos para obtener un “verde”.

## Verificaciones realizadas

| Comprobación | Resultado |
|---|---|
| Generación reproducible y `--check` | Aprobado: cuatro colecciones y 60 escenarios. |
| Tests específicos del generador | 8 aprobados. |
| Suite Python completa de `tools/` | 53 aprobados, sin fallos. |
| Esquema oficial Postman Collection v2.1 | Las cuatro colecciones son válidas. |
| Sintaxis JavaScript | 120 scripts válidos: GIVEN y THEN de los 60 escenarios. |
| Pruebas de compatibilidad Newman | 5 pruebas aprobadas. |
| Backend real / Postman | Pendiente; no declarar PASSED. |
| Selenium de extremo a extremo | Pendiente. |

Las cinco pruebas de compatibilidad comprueban:

1. Sintaxis de todos los scripts exportados.
2. Ejecución de **19 escenarios** de autenticación, perfil y administración contra un **doble HTTP**,
   con recuperación del teléfono y de las metas.
3. Bloqueo efectivo de escrituras si `allowWrites=false`.
4. Una preparación fallida no ejecuta la inscripción principal.
5. Un fallo de cleanup se registra y el escenario siguiente vuelve a intentar la recuperación.

No se simula que ese doble sea Spring Boot: **no valida JWT reales, SQL, transacciones ni reglas
del backend**. Su objetivo es detectar errores de scripts y de compatibilidad del sandbox.
Las pruebas JWT reales de las etapas anteriores son verificaciones distintas.

## Reproducir las comprobaciones de scripts

Las dependencias Node de esta validación se instalaron fuera del repositorio:

```bash
npm install --prefix /tmp/opencode/postman-validation --no-save --ignore-scripts \
  --no-audit --no-fund newman chai@4 ajv ajv-formats ajv-draft-04
POSTMAN_TOOLS_DIR=/tmp/opencode/postman-validation node --test tools/postman/runtime.test.cjs
```

Usar Node 22.12+ y Python 3. Las instrucciones de ejecución real están en [POSTMAN.md](POSTMAN.md).
Los resultados definitivos se deben registrar tras ejecutar las cuatro colecciones sobre la
base de pruebas, adjuntando reportes y sin ocultar fallos de GIVEN/THEN/CLEANUP.

## Conservación del trabajo

Las nuevas colecciones están en `docs/api/jwt/` y tienen IDs nuevos.
Las exportaciones antiguas y el entorno anterior no se modificaron.
No se editaron las colecciones del workspace privado ni se hicieron commits, push o PR.
