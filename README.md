# RutaLimpia - Servicio de Rutas

Construye la hoja de ruta de cada camión y registra el resultado de cada parada. Puerto 8084. Base de datos: `db_rutas` (MySQL).

## Endpoints públicos (vía API Gateway, solo conductores)

Requieren JWT. API Gateway envía `X-Usuario-Id` y `X-Rol`; si falta alguno de los dos, el servicio responde 400.

| Método | Ruta | Regla |
|---|---|---|
| GET | `/v1/rutas/conductor/{conductorId}/hojas` | Solo rol `CONDUCTOR`. Si `conductorId` no es el suyo, lista vacía. Otro rol: 403. |
| GET | `/v1/rutas/hojas/{hojaRutaId}/paradas` | Solo rol `CONDUCTOR` y dueño de la hoja. Hoja ajena o inexistente: 404. Otro rol: 403. |
| PUT | `/v1/rutas/paradas/{id}/resultado` | Body: `{estado: "REALIZADA" \| "NO_REALIZADA"}`. Sin el campo `estado` (body `{}`) se asume `NO_REALIZADA`. Otro valor: 400. Parada ajena o inexistente: 404. Otro rol: 403. Tras guardar, notifica a Solicitudes (ver abajo). |

### Notificación a Solicitudes

Al registrar un resultado, el servicio guarda la parada y luego llama a `PUT {solicitudes.url}/v1/solicitudes/{solicitudId}/estado` (timeout de conexión 3 s, de lectura 5 s). Si la parada no tiene `solicitudId`, no hay llamada.

Si la llamada falla (sin respuesta o con un error de Solicitudes), responde **503** con `{"error": "El resultado quedó registrado, pero no se pudo notificar a Solicitudes. Reintente: la operación es segura de repetir."}`. La parada queda guardada en `db_rutas`, pero la solicitud puede quedar sin actualizar: el conductor debe reintentar. Reenviar el mismo estado es seguro (idempotente).

## Endpoints internos (red privada, sin ruta de gateway)

| Método | Ruta | Uso |
|---|---|---|
| POST | `/v1/rutas/hojas` | Body: `{conductorId, camionId, fecha}`. Crea la hoja y responde 200. Hay una hoja por conductor y día: si ya existe, devuelve la misma sin modificarla (tampoco cambia el camión). Lo usa la Lambda de asignación. |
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
docker run -d --name rutas --network rutalimpia-net -p 8084:8084 -e DB_URL="jdbc:mysql://mysql-rl:3306/db_rutas?createDatabaseIfNotExist=true" -e DB_USER=root -e DB_PASSWORD=root -e SOLICITUDES_URL=http://solicitudes:8082 rutalimpia/rutas:1.0
```

Comprobar el estado:

```
curl http://localhost:8084/actuator/health
docker ps   # la columna STATUS debe mostrar (healthy)
```

La clave `root` es solo para pruebas locales.

Para registrar resultados de paradas, el contenedor `solicitudes` debe estar corriendo en la misma red (ver el README de ms-solicitudes). Dentro de la red de Docker, `SOLICITUDES_URL` usa el nombre del servicio (`http://solicitudes:8082`), no `localhost`, que es el propio contenedor.

### Variables de entorno

| Variable | Valor por defecto | Uso |
|---|---|---|
| `PORT` | `8084` | Puerto HTTP. El `HEALTHCHECK` usa el mismo valor. Si se cambia, ajustar también `-p` (por ejemplo `-e PORT=9090 -p 9090:9090`). |
| `DB_URL` | `jdbc:mysql://localhost:3307/db_rutas?createDatabaseIfNotExist=true` | URL JDBC. En contenedor se debe definir, porque `localhost` es el propio contenedor. |
| `DB_USER` | `root` | Usuario de la base de datos. |
| `DB_PASSWORD` | secret `db_password`; si no existe, vacío | Clave de la base de datos. |
| `SHOW_SQL` | `false` | Muestra en el log las sentencias SQL. |
| `SOLICITUDES_URL` | `http://localhost:8082` | URL base de ms-solicitudes. En contenedor se debe definir (`http://solicitudes:8082`). |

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
