# Incidente del 3 de noviembre de 2026 — Transferencias duplicadas

> Las líneas citadas son las del registro de la sección 4.1 del enunciado (columna `01`–`30`).

## Resumen
El cliente C-233 (empresa, cuenta **0012000017**, la recaudadora) confirmó una transferencia de 12.500.000 a XXXXXX4410. Se ejecutó **dos veces** (T-90311 y T-90342, líneas 08 y 17): 25.000.000 + 100.000 de GMF debitados en lugar de 12.550.000. El servidor hizo exactamente lo que se le pidió; el duplicado lo provocó el usuario al reintentar, porque **la web le dijo que la primera había fallado cuando había sido exitosa**. Solo lo sufren empresas porque solo sus cuentas tienen un listado tan grande que su consulta supera el corte de 10 s de la pasarela.

## Hipótesis y cómo descarté cada una
| # | Hipótesis | Evidencia (líneas del registro) | Resultado |
|---|---|---|---|
| H1 | La pasarela reintentó el POST automáticamente | Cada POST tiene un `req` distinto (r-5523 línea 07, r-5540 línea 16) y cada uno va precedido de un `confirmar` explícito de la web (líneas 06 y 15). Un reintento de la pasarela reutilizaría el req y no tendría un `confirmar` previo. | Descartada |
| H2 | Doble clic o doble envío en el botón | Entre las dos confirmaciones hay **22,8 s** (09:14:41.020 → 09:15:03.877, líneas 06 y 15). Un doble clic ocurre en milisegundos. | Descartada |
| H3 | El servidor falló al debitar y la web reintentó con razón | Ambos POST respondieron **201 en ~150 ms** con estado EXITOSA (líneas 08–09 y 17–18). El POST nunca falló. | Descartada |
| H4 | Concurrencia app + portal sobre la misma cuenta | Todo ocurre en **una sola sesión web** `s-8f2` (líneas 01–24); no hay tráfico de otro canal. | Descartada |
| H5 | El POST es lento y la pasarela lo cortó | Los POST tardan 148–150 ms (líneas 09, 18). Lo que se corta a los 10 s es el **GET del listado** (líneas 03, 12, 21). | Descartada |
| H6 | **La web presenta el 504 del GET de recarga como fallo de la transferencia y el usuario reintenta** | Línea 10: `POST 201, recarga listado`. Líneas 11–12: el GET r-5524 se corta con 504. Línea 13: `transferir HTTP 504, muestra "No pudimos completar tu transferencia"`. El usuario reintenta 12 s después (línea 15) y el patrón se repite (líneas 19–22). | **Confirmada** |
| H7 | ¿Por qué solo empresas? El GET es lento solo para cuentas con gran volumen | Cuenta 0012000017: el api responde en 10.231–10.265 ms (líneas 05, 14, 23), siempre justo después del corte de 10 s. Cuenta de persona 0012000033: **38 ms** (línea 27) y su flujo termina bien (líneas 28–30). La recaudadora acumula ~1,8 M transferencias (sección 6): el GET no pagina ni usa índice. | **Confirmada** (factor contribuyente) |

## Causa raíz
- **Causa:** la web encadena el POST y la recarga del listado en el mismo flujo de "transferir" y trata **cualquier** error de esa cadena como fallo de la transferencia. Cuando el GET de recarga se corta (504), muestra "No pudimos completar tu transferencia. Intenta de nuevo." sobre una transferencia que ya fue exitosa, y el usuario la repite.
- **Capa donde está:** **cliente (web)**.
- **Líneas que la prueban:** 08–10 (POST 201 y la web lo registra), 11–12 (el que falla es el GET), **13** (la web atribuye el 504 a `transferir`), 15–17 (reintento → segundo débito); se repite en 19–22.

**Factores que lo hicieron posible** (no son la causa raíz, pero sin ellos no habría incidente):
1. **Servidor/datos:** `GET /cuentas/{numero}/transferencias` sin paginación ni índice → >10 s para la recaudadora (líneas 02–05).
2. **Servidor:** el POST no es idempotente: dos solicitudes idénticas producen dos débitos.
3. **Hallazgo adicional:** 12.500.000 supera el máximo por transferencia (5.000.000) y el límite diario; la versión actual tampoco lo valida. Con las reglas vigentes ninguna de las dos transferencias habría pasado.

## Corrección
1. **Web:** separar el resultado del POST del estado del listado. Un 201 se informa como éxito siempre; si la recarga falla, se muestra un aviso aparte ("no pudimos actualizar el listado") con su propio botón de reintento, que **solo** repite el GET.
2. **Web:** si el POST no tiene respuesta (red, timeout, 5xx), el mensaje es "no pudimos confirmar el resultado; revisa el listado", nunca "falló".
3. **Servidor:** cabecera `Idempotency-Key` en el POST; la web genera una clave por operación y la reutiliza en los reintentos. Un reintento devuelve la respuesta original sin volver a debitar.
4. **Servidor:** GET paginado por cursor (keyset) e índices por cuenta y fecha.
5. Revertir T-90342 (y evaluar T-90311 frente al límite) para las tres empresas afectadas.

## Prevención
- Prueba de regresión en la web que simula **POST 201 + GET 504** y exige que se muestre éxito.
- Prueba de servidor: misma clave de idempotencia en serie y en paralelo → un solo débito.
- Límite máximo de página en el GET (50) y validación de formato/limite diario en el servidor.
- Monitoreo: alerta por p95 del GET por cuenta > 1 s (muy por debajo del corte de 10 s de la pasarela) y alerta por pares de transferencias idénticas (origen, destino, monto) en menos de 2 minutos.
- Prueba de rendimiento con el volumen real de la recaudadora antes de cada versión.

## Cómo mi corte lo evita
| Medida | Dónde se ve (archivo / prueba) |
|---|---|
| Éxito del POST y error del listado son estados separados | [transferir.ts](frontend/src/app/features/transferir/transferir.ts) (`confirmar`, `cargarListado`, `errorListado`) |
| Regresión del incidente: 201 + 504 → se informa éxito | [transferir.spec.ts](frontend/src/app/features/transferir/transferir.spec.ts) — "regresión del incidente…" |
| Resultado incierto + reintento con la misma clave | [transferir.spec.ts](frontend/src/app/features/transferir/transferir.spec.ts) — "error de red: … reutiliza la misma clave" |
| POST idempotente (`Idempotency-Key` + `UNIQUE(cliente_id, idempotency_key)`, verificado tras bloquear las cuentas) | [RealizarTransferenciaService.java](backend/src/main/java/co/bancoandino/transferencias/aplicacion/servicio/RealizarTransferenciaService.java), [V1](backend/src/main/resources/db/migration/V1__esquema_cuentas_transferencias.sql); pruebas `reintentoConLaMismaClaveNoDuplicaElDebito` y `mismaClaveDeIdempotenciaEnParaleloSoloDebitaUnaVez` |
| GET paginado por cursor con índices `(cuenta_origen, fecha, id)` y `(cuenta_destino, fecha, id)` | [TransferenciaPersistenciaAdapter.java](backend/src/main/java/co/bancoandino/transferencias/infraestructura/salida/persistencia/TransferenciaPersistenciaAdapter.java); prueba `paginaPorCursorSinRepetirElementos` |
| Monto máximo y límite diario validados | [TransferenciaApiTest.java](backend/src/test/java/co/bancoandino/transferencias/infraestructura/TransferenciaApiTest.java) — `formatoInvalidoResponde400YNoSeRegistra`, `limiteDiarioSumaVariasTransferencias` |
| Botón deshabilitado mientras se envía (evita doble envío) | [transferir.html](frontend/src/app/features/transferir/transferir.html) |
