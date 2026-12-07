# Guía de extensión: consulta del comprobante de una transferencia

**Objetivo:** agregar un endpoint y su vista para consultar el comprobante de una transferencia, sin ayuda, siguiendo los patrones del corte.

## Antes de empezar
- Requisitos y comandos: ver [README.md](README.md). Corre las pruebas **antes** de tocar nada para saber que partes de verde.
- Lee estos archivos de referencia (copiarás su forma):
  - Backend, arquitectura hexagonal (`backend/src/main/java/co/bancoandino/transferencias/`):
    - `aplicacion/puerto/entrada/ConsultarMovimientosUseCase.java` → cómo se declara un caso de uso de consulta.
    - `aplicacion/servicio/ConsultasService.java` → cómo se verifica que la cuenta sea del cliente.
    - `infraestructura/entrada/rest/TransferenciaController.java` y `dto/Respuestas.java` → controlador y DTO.
    - `infraestructura/entrada/rest/ManejadorErrores.java` → formato de errores `{codigo, mensaje}`.
  - Frontend (`frontend/src/app/`): `services/transferencias-api.ts`, `features/transferir/`.
- Regla de capas: `dominio` no conoce Spring; `aplicacion` solo conoce `dominio` y sus puertos; todo lo de Spring/HTTP/BD va en `infraestructura`.

## Paso 1. Backend: contrato del endpoint
```
GET /transferencias/{id}/comprobante
Cabecera: X-Cliente-Id: C-233
200: {"id","fecha","estado","cuentaOrigen","cuentaDestino","monto","gmf","total","descripcion","motivo"}
401: sin X-Cliente-Id          404: no existe o no es del cliente
```
- `id` es el UUID de la transferencia: **sí** puede ir en la URL (no es un dato sensible). Un número de cuenta **no**.
- `cuentaOrigen` es del cliente, pero `cuentaDestino` es de un tercero → **siempre enmascarada** (`XXXXXX4410`). Para simplificar y no equivocarse, enmascara ambas.
- Responde **404 tanto si no existe como si es de otro cliente**: así no revelas qué ids existen.
- Solo el cliente dueño de la cuenta **origen** ve el comprobante (el destinatario ve el movimiento en su listado). No muestres comprobantes de intentos `ORIGEN_NO_AUTORIZADO`.

## Paso 2. Backend: implementación
1. **Dominio:** no hace falta un modelo nuevo; usa `Transferencia`.
2. **Puerto de salida:** en `TransferenciaRepositorioPort` agrega `Optional<Transferencia> buscarPorId(String id);` e impleméntalo en `TransferenciaPersistenciaAdapter` (usa `TransferenciaJpaRepository.findById` y el mapeo existente a dominio).
3. **Caso de uso (puerto de entrada):** `aplicacion/puerto/entrada/ConsultarComprobanteUseCase.java`
   ```java
   public interface ConsultarComprobanteUseCase {
       Transferencia comprobante(String clienteId, String id); // lanza ComprobanteNoEncontradoException
   }
   ```
4. **Servicio:** impleméntalo en `ConsultasService` (Java puro, sin anotaciones):
   ```java
   return transferencias.buscarPorId(id)
       .filter(t -> t.clienteId().equals(clienteId) && !t.esNoAutorizada())
       .orElseThrow(ComprobanteNoEncontradoException::new);
   ```
   Crea `dominio/excepcion/ComprobanteNoEncontradoException` y mapéala a **404** `{"codigo":"NO_ENCONTRADO", ...}` en `ManejadorErrores`.
5. **Ensamblado:** en `infraestructura/config/CasosDeUsoConfig` expón `ConsultasService` también como `ConsultarComprobanteUseCase`.
6. **DTO:** en `dto/Respuestas.java` agrega `record ComprobanteResponse(...)` con un `static de(Transferencia t)` que use `Enmascarador.cuenta(...)` para las cuentas y calcule `total = monto + gmf`.
7. **Controlador:** en `TransferenciaController` agrega `@GetMapping("/transferencias/{id}/comprobante")`, valida el id con `@Pattern` de UUID (si no cumple → 400) y recibe `X-Cliente-Id` igual que los demás endpoints.
8. **Logs:** si registras algo, solo el id y el cliente. Nunca cuentas completas.

## Paso 3. Backend: pruebas
Archivo de referencia: `backend/src/test/java/.../infraestructura/TransferenciaApiTest.java` (agrega un `@Nested class Comprobante`). Casos:
- [ ] Transferencia exitosa propia → 200 con monto, GMF, total y **cuentas enmascaradas** (`XXXXXX4410`).
- [ ] Transferencia rechazada propia → 200 con `estado RECHAZADA` y `motivo`.
- [ ] Transferencia de otro cliente → **404** (no 403).
- [ ] Id inexistente → 404. Id con formato inválido → 400. Sin `X-Cliente-Id` → 401.
- [ ] Prueba unitaria del filtro en `ConsultasService` si agregas lógica.

Corre `cd backend && ./mvnw test`.

## Paso 4. Frontend: servicio y vista
1. **Modelo:** en `domain/models/transferencia.ts` agrega la interfaz `Comprobante`.
2. **Servicio:** en `services/transferencias-api.ts`:
   ```ts
   comprobante(id: string): Observable<Comprobante> {
     return this.http.get<Comprobante>(`${environment.apiUrl}/transferencias/${id}/comprobante`);
   }
   ```
   El interceptor de `core/interceptors` ya agrega `X-Cliente-Id`.
3. **Vista:** crea `features/comprobante/` (componente standalone, `.html`, `.scss`). Ábrela desde el mensaje de éxito y desde cada fila del listado (botón "Ver comprobante" con `aria-label` que incluya fecha y monto).
4. **Accesibilidad:** título `h2`, datos en `<dl>`, foco al título al abrir, botón "Volver" que regrese el foco al botón que lo abrió, estado de carga con `role="status"` y error con `role="alert"`; botones de 44 px de alto como mínimo.
5. **Datos sensibles:** muestra solo lo que llega del servidor (ya enmascarado); no guardes el comprobante en `localStorage`/`sessionStorage`; si agregas una ruta, que lleve solo el id.
6. **Errores:** 404 → "No encontramos este comprobante"; red/5xx → "No pudimos cargar el comprobante" con botón Reintentar. Nunca digas que la transferencia falló (ver INCIDENTE.md).

## Paso 5. Frontend: pruebas
Archivo de referencia: `features/transferir/transferir.spec.ts` (usa `HttpTestingController`). Casos:
- [ ] 200 → muestra monto, GMF, total y cuentas enmascaradas.
- [ ] 404 → mensaje de no encontrado. Error de red → mensaje y botón Reintentar.
- [ ] Revisión de **axe-core** sin violaciones (copia la prueba de accesibilidad existente).

Corre `cd frontend && npx ng test --watch=false`.

## Checklist final
- [ ] Las pruebas pasan con el comando único del README
- [ ] Ningún número de cuenta de tercero completo en la URL, el almacenamiento del navegador ni los registros
- [ ] La revisión de accesibilidad pasa sin violaciones
- [ ] Decisión registrada en DECISIONES.md
