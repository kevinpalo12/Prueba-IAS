# Transferencias — Banco Cooperativo Andino

Corte vertical de transferencias entre cuentas del mismo banco: API (Spring Boot), persistencia (H2 en archivo) y pantalla **Transferir** (Angular).

## Requisitos

- Java 17
- Node.js 22 y npm

## Estructura

```
backend/    API REST Spring Boot (hexagonal) + Flyway + H2 en archivo (./data) + OAuth2/JWT
frontend/   Aplicación Angular (core / domain / services / shared / features)
perf/       Script de carga (Node, sin dependencias)
scripts/    Comando único de pruebas
```

## Instalar

```bash
cd frontend && npm install
```

El backend descarga sus dependencias con el Maven wrapper la primera vez que se ejecuta.

## Ejecutar

```bash
# Backend (http://localhost:8080). Crea y migra la base en backend/data/ al arrancar.
cd backend && ./mvnw spring-boot:run      # Windows: mvnw.cmd spring-boot:run

# Frontend (http://localhost:4200). Redirige /api al backend con proxy.conf.json.
cd frontend && npm start
```

En la pantalla se elige el cliente simulado (C-233, C-104, C-118, C-150, C-301); la web pide su token al emisor de desarrollo.

## Probar

**Comando único** (desde la raíz; corre backend y frontend y falla si alguno falla):

```bash
npm test
```

- Backend: JUnit 5 + MockMvc sobre H2 en archivo de prueba (`backend/target/test-db`, se reconstruye en cada ejecución). Cubre reglas de negocio con las cuentas semilla y sus casos límite, idempotencia, concurrencia y seguridad (JWT).
- Frontend: Vitest + jsdom. Flujos de éxito, rechazo, error de red, regresión del incidente, validaciones, expiración por inactividad y **revisión automática de accesibilidad con axe-core** (WCAG 2.x A/AA).

**Rendimiento** (con el backend corriendo):

```bash
npm run perf
```

20 solicitudes concurrentes; reporta p50/p95 y los compara con los umbrales (GET ≤ 300 ms, POST ≤ 500 ms). Resultados en DECISIONES.md.

## API

Autenticación: **OAuth2 Bearer (JWT)** + cabecera `X-Cliente-Id` del contrato; el `sub` del token debe coincidir con `X-Cliente-Id` (ver D-11). Errores siempre como `{"codigo", "mensaje"}`.

| Método y ruta | Descripción | Respuestas |
|---|---|---|
| `POST /auth/token` | **Solo desarrollo** (`app.jwt.emisor-dev=true`): emite un JWT de 15 min. Cuerpo `{"clienteId":"C-118"}` | 200 `{accessToken, tokenType, expiresIn}` |
| `GET /cuentas` | Cuentas propias del cliente (selector de origen) | 200 `[{numero, tipo, estado, saldo, exentaGmf}]` · 401 |
| `POST /transferencias` | Cuerpo `{cuentaOrigen, cuentaDestino, monto, descripcion?}`. Cabecera opcional `Idempotency-Key` (8–64 caracteres `[A-Za-z0-9-]`): un reintento con la misma clave devuelve la respuesta original sin volver a debitar | 201 `{id, estado, monto, gmf, saldoOrigen, fecha}` · 400 formato · 401 sin token o cabecera · 403 origen ajeno o inexistente · 409 misma clave en curso · 422 `{id, estado: "RECHAZADA", motivo}` |
| `GET /cuentas/{numero}/transferencias?limite=20&cursor=…` | Enviadas y recibidas, más recientes primero, contraparte enmascarada (`XXXXXX4410`). `limite` 1–50 (20 por defecto); `cursor` opaco de la página anterior | 200 `{items: [{id, fecha, sentido, contraparte, monto, gmf, estado}], siguienteCursor}` · 400 · 401 · 403 cuenta ajena |

Ejemplo:

```bash
TOKEN=$(curl -s -X POST localhost:8080/auth/token -H 'Content-Type: application/json' \
  -d '{"clienteId":"C-118"}' | node -pe 'JSON.parse(require("fs").readFileSync(0)).accessToken')

curl -X POST localhost:8080/transferencias \
  -H "Authorization: Bearer $TOKEN" -H 'X-Cliente-Id: C-118' -H 'Idempotency-Key: 7f1c2a9e-0001' \
  -H 'Content-Type: application/json' \
  -d '{"cuentaOrigen":"0012000033","cuentaDestino":"0012004410","monto":200000,"descripcion":"Pago factura 118"}'
```

Configuración sensible: el secreto del JWT se toma de la variable `APP_JWT_SECRETO` (el valor por defecto es solo para desarrollo).

## Documentación

- [DECISIONES.md](DECISIONES.md): registro de decisiones y supuestos
- [INCIDENTE.md](INCIDENTE.md): análisis del incidente del 3 de noviembre
- [RIESGOS.md](RIESGOS.md): riesgos técnicos
- [GUIA-EXTENSION.md](GUIA-EXTENSION.md): cómo agregar la consulta del comprobante
