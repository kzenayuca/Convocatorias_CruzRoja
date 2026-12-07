# DA-07 · Listado paginado de convocatorias

Resuelve [DA-07](REVISION_DISENO_ARQUITECTURA.md#da-07) (issue #119).

## Contrato

`GET /api/v1/callouts?history=false&page=0&size=20&q=texto&statuses=CERRADA`

| Parámetro | Valor por defecto | Regla |
|---|---|---|
| `history` | `false` | `false`: servicios que no han terminado; `true`: terminados. |
| `page` | `0` | Página desde 0. Negativa → 400. |
| `size` | `20` | Entre 1 y 100. Fuera de rango → 400. |
| `q` | — | Busca en código, título, tipo y lugar, sin distinguir mayúsculas (`%` y `_` son literales). Máximo 100 caracteres. |
| `statuses` | — | Solo con `q`: agrega las convocatorias de esos estados. El cliente envía los estados cuya etiqueta visible contiene el texto. |

Respuesta:

```json
{ "items": [ { "id": "…", "title": "…", "my_enrollment": null, "...": "..." } ],
  "page": 0, "size": 20, "totalItems": 41, "totalPages": 3 }
```

Cada elemento de `items` conserva el JSON anterior de la convocatoria. El orden sigue siendo `start_at, id`.

## Diseño

- **Filtro antes de paginar.** `CalloutQuery` (aplicación) decide quién consulta y qué reglas le aplican;
  `JdbcCalloutRepository.page` las traduce a SQL: historial por `end_at`, gestión del responsable,
  asistencia propia en historial y publicación + compatibilidad en vigentes. Para un voluntario activo,
  `compatible` equivale a ciclo anual del año del servicio y ausencia de cruce: siempre califica para
  `GRADUADO` (graduado) o `FORMACION` (no graduado), que no exigen cupo.
- **Lecturas por lote.** `CalloutFacts` separa las tres lecturas que usan las reglas (equipo, participante,
  ciclo anual). `PreloadedCalloutFacts` las carga una vez por página y `CalloutWorkflow.reading(...)`
  evalúa las mismas reglas sobre esos datos. Las inscripciones propias y los teléfonos de responsables
  también se leen por lote; el teléfono solo se consulta donde el actor puede verlo.
- **Índices.** `V2__callout_listing_indexes.sql` añade índices para el orden, el filtro de fin y la
  asistencia propia.
- **Frontend.** La búsqueda se envía al servidor tras 300 ms sin escribir y vuelve a la página 1;
  la navegación muestra página, total y botones Anterior/Siguiente.

## Medición

Sentencias SQL por solicitud con 24 servicios vigentes y tamaño de página 20, contadas al ejecutar
el código real contra PostgreSQL 16:

| Historial | Actor | Antes (todo el listado) | Después (por página) |
|---|---|---|---|
| 25 | Jefatura, vigentes | 131 | 6 |
| 25 | Voluntario, historial | 50 | 6 |
| 100 | Jefatura, historial | 521 | 6 |
| 100 | Voluntario, historial | 200 | 7 |
| 400 | Jefatura, historial | 2081 | 6 |
| 400 | Voluntario, historial | 810 | 7 |

Antes: una lectura de **todas** las convocatorias más ~5 consultas por convocatoria.
Después: conteo + página + equipos + inscripciones propias + participante + ciclo anual
(+ teléfonos si corresponde), sin depender del historial ni del tamaño de página.

Equivalencia: para jefatura, voluntario, graduado, responsable e inactivo, en vigentes e historial,
la concatenación de todas las páginas es idéntica (mismos elementos, orden y campos) a la respuesta anterior.
La búsqueda en servidor coincide con el filtro anterior del cliente en 60 casos, incluidos `%`, `_` y etiquetas de estado.

La latencia no se midió: depende del despliegue. `CalloutListingQueryCountTest` repite la medición
de sentencias con `TEST_DB_URL`.
