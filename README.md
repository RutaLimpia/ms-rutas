# RutaLimpia - Servicio de Rutas

Construye la hoja de ruta de cada camión y registra el resultado de cada parada. Puerto 8084. Base de datos: `db_rutas` (MySQL).

## Endpoints públicos (vía API Gateway, solo conductores)

Requieren JWT. API Gateway envía `X-Usuario-Id` y `X-Rol`.

| Método | Ruta | Regla |
|---|---|---|
| GET | `/v1/rutas/conductor/{conductorId}/hojas` | Solo rol `CONDUCTOR`. Si `conductorId` no es el suyo, lista vacía. Otro rol: 403. |
| GET | `/v1/rutas/hojas/{hojaRutaId}/paradas` | Solo rol `CONDUCTOR` y dueño de la hoja. Hoja ajena o inexistente: 404. Otro rol: 403. |
| PUT | `/v1/rutas/paradas/{id}/resultado` | Body: `{estado: "REALIZADA" \| "NO_REALIZADA"}`. Sin estado se asume `NO_REALIZADA`. Otro valor: 400. Parada ajena o inexistente: 404. Otro rol: 403. |

## Endpoints internos (red privada, sin ruta de gateway)

| Método | Ruta | Uso |
|---|---|---|
| POST | `/v1/rutas/hojas` | Crear hoja. Lo usa la Lambda de asignación. |
| POST | `/v1/rutas/paradas` | Crear parada en estado `PENDIENTE`. Lo usa la Lambda de asignación. |

## Ejecutar

```
mvn spring-boot:run   # desde la carpeta ms-rutas
```

## Pruebas

```
mvn test
```
