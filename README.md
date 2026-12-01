# RutaLimpia - Servicio de Rutas

[![CI/CD](https://github.com/RutaLimpia/ms-rutas/actions/workflows/ci-cd.yml/badge.svg)](https://github.com/RutaLimpia/ms-rutas/actions/workflows/ci-cd.yml)

Construye la hoja de ruta de cada camión y registra el resultado de cada parada. Puerto 8084. Base de datos: `db_rutas` (MySQL).

## Endpoints públicos (vía API Gateway, solo conductores)

Requieren JWT. API Gateway envía `X-Usuario-Id` y `X-Rol`; si falta alguno de los dos, el servicio responde 400.

| Método | Ruta | Regla |
|---|---|---|
| GET | `/v1/rutas/conductor/{conductorId}/hojas` | Solo rol `CONDUCTOR`. Si `conductorId` no es el suyo, lista vacía. Otro rol: 403. |
| GET | `/v1/rutas/hojas/{hojaRutaId}/paradas` | Solo rol `CONDUCTOR` y dueño de la hoja. Hoja ajena o inexistente: 404. Otro rol: 403. |
| PUT | `/v1/rutas/paradas/{id}/resultado` | Body: `{estado: "REALIZADA" \| "NO_REALIZADA"}`. Sin el campo `estado` (body `{}`) se asume `NO_REALIZADA`. Otro valor: 400. Parada ajena o inexistente: 404. Otro rol: 403. Tras guardar, libera la capacidad del camión y notifica a Solicitudes (ver abajo). |

### Qué pasa al registrar un resultado

En este orden:

1. Guarda el estado de la parada.
2. Si la parada no tiene `camionLiberado`, llama a `POST {flota.url}/v1/flota/camiones/{camionId}/liberar` con el camión de la hoja y marca `camionLiberado = true`. Vale para `REALIZADA` y `NO_REALIZADA`: en ambos casos el retiro deja de ocupar capacidad.
3. Notifica a Solicitudes con `PUT {solicitudes.url}/v1/solicitudes/{solicitudId}/estado`, si la parada tiene `solicitudId`.

Las llamadas usan timeout de conexión de 3 s y de lectura de 5 s.

Si Flota o Solicitudes fallan (sin respuesta o con un error), responde **503** con `{"error": "El resultado quedó registrado, pero no se pudo notificar a Solicitudes. Reintente: la operación es segura de repetir."}`. La parada queda guardada en `db_rutas`; el conductor debe reintentar y el reintento completa lo que falte:

- Si falló Flota, vuelve a pedir la liberación y luego notifica.
- Si falló Solicitudes, no libera otra vez (`camionLiberado` ya es `true`) y solo notifica.
- Un **409** de Flota (no había retiros que liberar) se trata como liberado, para no dejar la parada reintentando para siempre.

**Límites conocidos.** `liberar` no identifica el retiro. El camión se podría liberar dos veces si Flota aplica la liberación pero la respuesta se pierde (timeout), si falla la base justo antes de marcar `camionLiberado`, o si llegan dos registros simultáneos de la misma parada. La solución de fondo es que Flota reciba un identificador del retiro y sea idempotente.

## Endpoints internos (red privada, sin ruta de gateway)

| Método | Ruta | Uso |
|---|---|---|
| POST | `/v1/rutas/hojas` | Body: `{conductorId, camionId, fecha}`, los tres obligatorios (si no, 400). Crea la hoja y responde 200. Hay **una hoja por camión y día**: si ya existe, devuelve la misma sin modificarla. Una restricción única `(camion_id, fecha)` impide duplicarla aunque lleguen dos peticiones a la vez. La hoja guarda el `conductorId`, y las consultas del conductor usan ese campo: un conductor con dos camiones ve dos hojas. Lo usa la Lambda de asignación. |
| POST | `/v1/rutas/paradas` | Body: `{hojaRutaId, solicitudId, direccion, tipoResiduo}`. Crea la parada en estado `PENDIENTE` y responde 200. Es idempotente por `solicitudId`: si ya hay una parada para esa solicitud, la devuelve sin modificarla y no crea otra. `hojaRutaId` y `solicitudId` son obligatorios y la hoja debe existir; si no, responde 400. Lo usa la Lambda de asignación. **Límite conocido:** dos entregas simultáneas del mismo mensaje podrían crear paradas duplicadas. Es improbable, porque la Lambda solo asigna solicitudes `PENDIENTE`. La solución de fondo sería una cola SQS FIFO con deduplicación por `solicitudId`. |

## Ejecutar

```
mvn spring-boot:run   # desde la carpeta ms-rutas
```

## Pruebas

```
mvn test
```

## Docker

Requiere Docker en ejecución, con BuildKit (activo por defecto desde Docker 23). Los comandos usan la red `rutalimpia-net` y el contenedor `mysql-rl`, compartidos con los demás microservicios.

Preparar la red y MySQL (una sola vez; omitir si ya existen):

```
docker network create rutalimpia-net
docker run -d --name mysql-rl --network rutalimpia-net -e MYSQL_ROOT_PASSWORD=root -p 3308:3306 mysql:8.4
```

Construir y ejecutar (esperar antes a que MySQL acepte conexiones):

```
docker build -t rutalimpia/rutas:1.0 .
docker run -d --name rutas --network rutalimpia-net -p 8084:8084 -e DB_URL="jdbc:mysql://mysql-rl:3306/db_rutas?createDatabaseIfNotExist=true" -e DB_USER=root -e DB_PASSWORD=root -e SOLICITUDES_URL=http://solicitudes:8082 -e FLOTA_URL=http://flota:8083 rutalimpia/rutas:1.0
```

Comprobar el estado:

```
curl http://localhost:8084/actuator/health
docker ps   # la columna STATUS debe mostrar (healthy)
```

La clave `root` es solo para pruebas locales.

Para registrar resultados de paradas, los contenedores `flota` y `solicitudes` deben estar corriendo en la misma red (ver sus README). Dentro de la red de Docker, `FLOTA_URL` y `SOLICITUDES_URL` usan el nombre del servicio (`http://flota:8083`, `http://solicitudes:8082`), no `localhost`, que es el propio contenedor.

### Variables de entorno

| Variable | Valor por defecto | Uso |
|---|---|---|
| `PORT` | `8084` | Puerto HTTP. El `HEALTHCHECK` usa el mismo valor. Si se cambia, ajustar también `-p` (por ejemplo `-e PORT=9090 -p 9090:9090`). |
| `DB_URL` | `jdbc:mysql://localhost:3307/db_rutas?createDatabaseIfNotExist=true` | URL JDBC. En contenedor se debe definir, porque `localhost` es el propio contenedor. |
| `DB_USER` | `root` | Usuario de la base de datos. |
| `DB_PASSWORD` | secret `db_password`; si no existe, vacío | Clave de la base de datos. |
| `SHOW_SQL` | `false` | Muestra en el log las sentencias SQL. |
| `SOLICITUDES_URL` | `http://localhost:8082` | URL base de ms-solicitudes. En contenedor se debe definir (`http://solicitudes:8082`). |
| `FLOTA_URL` | `http://localhost:8083` | URL base de ms-flota. En contenedor se debe definir (`http://flota:8083`). |

La imagen define además `JAVA_TOOL_OPTIONS` (por defecto `-XX:MaxRAMPercentage=75`), que la JVM lee automáticamente. Al redefinirla con `-e` se reemplaza el valor completo.

### Docker secrets (Swarm)

La aplicación carga como propiedades los archivos de `/run/secrets/` (`spring.config.import=optional:configtree:/run/secrets/`). La clave se resuelve en este orden:

1. Variable de entorno `DB_PASSWORD`.
2. Archivo `/run/secrets/db_password`.
3. Vacío.

En Swarm, crear el secret, asociarlo al servicio (`--secret db_password`) y **no** definir `DB_PASSWORD`, porque tiene prioridad:

```
printf '%s' '<clave>' | docker secret create db_password -
```

### Buenas prácticas del Dockerfile

- **Multi-stage:** Maven y el JDK quedan en la etapa de build; la imagen final solo lleva el JRE y la aplicación.
- **Caché de dependencias:** `pom.xml` se copia y resuelve (`dependency:go-offline`) antes que `src`, así un cambio de código reutiliza esa capa. Además, `RUN --mount=type=cache` conserva el repositorio de Maven entre builds sin incluirlo en la imagen.
- **Imágenes reproducibles:** las dos imágenes base están fijadas por digest.
- **Capas de Spring Boot:** el jar se extrae en `dependencies`, `spring-boot-loader`, `snapshot-dependencies` y `application`. Al cambiar el código solo se vuelve a publicar la última, que es pequeña.
- **JRE Alpine:** `eclipse-temurin:21-jre-alpine` reduce el tamaño y la superficie de ataque.
- **Usuario no root:** el proceso corre como `spring`, sin permiso de escritura sobre `/app`.
- **Healthcheck:** consulta `/actuator/health` en el puerto `PORT`; Actuator expone solo `health` e `info`.
- **Apagado ordenado:** el `ENTRYPOINT` está en forma exec, sin shell, por lo que `java` es el PID 1 y recibe `SIGTERM`.
- **Memoria:** `MaxRAMPercentage=75` limita el heap según la memoria del contenedor.
- **Contexto reducido:** `.dockerignore` deja fuera `target/`, `.git/` y archivos del IDE.
- **Metadatos:** etiquetas OCI `title`, `description` y `source`.

Los tests no se ejecutan al construir la imagen (`-DskipTests`); corresponden al pipeline.

### Actualizar las imágenes base

Al estar fijadas por digest, no reciben parches solas. Para actualizarlas, descargar el tag, obtener el digest y reemplazarlo en el `FROM` correspondiente:

```
docker pull eclipse-temurin:21-jre-alpine
docker inspect --format "{{index .RepoDigests 0}}" eclipse-temurin:21-jre-alpine
```

Para la etapa de build, repetir con `maven:3.9-eclipse-temurin-21`.

Los paquetes de Alpine de la imagen final se actualizan al construir (`RUN apk upgrade --no-cache`): el digest fija la imagen base, no sus paquetes. Se agregó porque el escaneo de ECR marcó `zlib` (CRITICAL) y `openssl` (HIGH) en la imagen base fijada, cuando Alpine ya publicaba las versiones corregidas (`zlib 1.4-r0` y `openssl 3.5.10-r0`, que son las que trae la imagen). A cambio, dos construcciones del mismo código pueden diferir si Alpine publica paquetes nuevos entre una y otra.

## CI/CD

Pipeline: [`.github/workflows/ci-cd.yml`](.github/workflows/ci-cd.yml). Se ejecuta con cada push a `main` (salvo que solo cambien archivos `.md`) o a mano desde la pestaña Actions. Despliega **solo este servicio**, sin tocar a los demás.

```
 push a main
     │
     ▼
 ┌────────────────┐    ┌──────────────────────┐    ┌────────────────────────────────┐
 │ test           │───►│ build-push           │───►│ deploy                         │
 │ mvn verify     │    │ imagen → ECR         │    │ swarm-actualizar-servicio.sh   │
 │ reportes       │    │ tag = SHA del commit │    │ lock · espera · health         │
 │ surefire       │    │ escaneo de ECR       │    │ rollback automático            │
 └────────────────┘    └──────────────────────┘    │ tag desplegado → SSM           │
                                                   └────────────────────────────────┘
```

| Etapa | Qué hace |
|---|---|
| `test` | `mvn -B verify` con Java 21. Publica los reportes de surefire como artefacto y un resumen de pruebas (ejecutadas, fallidas y omitidas). |
| `build-push` | Construye la imagen (`linux/amd64`, caché de GitHub Actions) y la sube a ECR (`rutalimpia/rutas`) con el **SHA completo del commit** y `latest`, con la etiqueta `org.opencontainers.image.revision`. Espera el escaneo de ECR y resume los hallazgos por severidad. |
| `deploy` | Descarga los scripts de [`infraestructura`](https://github.com/RutaLimpia/infraestructura) y ejecuta `swarm-actualizar-servicio.sh rutas <sha>`: lock para que dos despliegues no choquen, `docker service update` con `start-first`, espera, comprobación de `/actuator/health` y registro del tag en `/rutalimpia/tag/rutas`. Se ejecuta en el entorno `dev` de GitHub, que muestra la URL del API. |

- **Credenciales de AWS:** los secrets `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` y `AWS_SESSION_TOKEN` son de la organización y **cambian en cada sesión del Learner Lab**. Al iniciar el lab, desde `infraestructura`: `bash aws/actualizar-credenciales-github.sh`. Sin el lab encendido y los secrets al día, el pipeline falla.
- **Trazabilidad:** del commit a la imagen (tag = SHA), de la imagen al commit (etiqueta OCI) y de ambos a lo que corre en el Swarm (`aws ssm get-parameter --name /rutalimpia/tag/rutas`). Cada ejecución deja un resumen con el servicio, el tag, el commit, la imagen y las réplicas.
- **Escaneo de ECR:** los hallazgos CRITICAL se muestran como advertencia visible, pero **no bloquean** el pipeline (decisión documentada en el workflow y en el README de infraestructura).
- **Si la actualización falla:** Swarm revierte solo, el job termina en error y `/rutalimpia/tag/rutas` conserva la versión anterior. Para volver a una versión: `bash aws/swarm-actualizar-servicio.sh rutas <tag anterior>`.
