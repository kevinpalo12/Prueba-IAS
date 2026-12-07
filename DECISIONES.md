# Registro de decisiones — DS-FS-20261119-277b
Inicio: 15:52 · Fin de la Parte 1: 16:56 · Fin: 17:35

## Supuestos
| # | Supuesto | Por qué lo asumí | Qué cambiaría si es falso |
|---|---|---|---|
| S-01 | La cuenta "corriente (recaudadora)" se guarda como tipo `CORRIENTE`, sin un tipo propio. | El enunciado no le asigna reglas de negocio distintas; solo difiere en volumen. | Agregaría el valor `RECAUDADORA` al CHECK de `tipo` y las reglas que le apliquen. |
| S-02 | El "día" del límite diario es el día calendario en hora de Colombia (America/Bogota). | Los asociados y el registro del incidente están en hora de Colombia. | Cambiaría solo el cálculo de inicio y fin del día; las fechas ya se guardan en UTC. |

## Decisiones
### D-01 Stack: Spring Boot + Angular + H2 en archivo
- **Tema:** stack
- **Contexto:** la tecnología es libre; la persistencia debe ser relacional o documental, no en memoria. Hay 120 minutos y una sustentación sin IA.
- **Alternativas consideradas:**
  - *Node + TypeScript (Fastify/Express) + SQLite:* arranque muy rápido.
  - *Spring Boot + MariaDB en Docker:* motor igual al de producción, pero exige levantar y mantener un contenedor durante la prueba.
  - *Spring Boot + Angular + H2 en archivo (elegida).*
- **Decisión:** backend Spring Boot 4.2 (Java 17), frontend Angular 22, base H2 en modo archivo.
- **Por qué:** es el stack que domino; H2 en archivo cumple "no memoria" sin instalar ni levantar un servidor de base de datos.
- **Consecuencias y trade-offs:** gano velocidad y cero infraestructura. Sacrifico la fidelidad con un motor de producción (ver D-02).
- **Dónde se ve:** `backend/pom.xml`, `frontend/package.json`.

### D-02 H2 en modo archivo con compatibilidad MariaDB
- **Tema:** datos
- **Contexto:** se necesita una base relacional persistente, transaccional y con bloqueos por fila para la concurrencia app/portal.
- **Alternativas consideradas:**
  - *H2 en modo memoria (`jdbc:h2:mem`):* lo más simple, pero los datos viven en RAM y se pierden al reiniciar; el enunciado exige que la persistencia sea "una base de datos relacional o documental, no memoria" (sección 6). El problema es el modo memoria, no H2.
  - *MariaDB/PostgreSQL:* lo correcto en producción, pero requiere un servidor.
  - *H2 en archivo (elegida).*
- **Decisión:** `jdbc:h2:file:./data/transferencias;MODE=MariaDB`; las pruebas usan otro archivo en `target/test-db`.
- **Por qué:** persiste en disco, soporta transacciones y `SELECT … FOR UPDATE`, y no requiere instalación.
- **Consecuencias y trade-offs:** no es el motor de producción; el rendimiento y el comportamiento de los bloqueos pueden diferir. Lo mitigo con SQL estándar y Flyway: migrar es cambiar el driver y la URL.
- **Dónde se ve:** `backend/src/main/resources/application.yml`, `backend/src/test/resources/application-test.yml`.

### D-03 Esquema gobernado por Flyway, no por Hibernate
- **Tema:** datos
- **Contexto:** el esquema debe ser reproducible, versionado y revisable.
- **Alternativas consideradas:**
  - *`ddl-auto=update`:* cero SQL, pero genera cambios no revisados y no controla CHECK ni índices.
  - *Flyway con migraciones SQL (elegida).*
- **Decisión:** migraciones `V1` (esquema) y `V2` (semilla) con Hibernate en `ddl-auto: validate`.
- **Por qué:** un sistema vigilado por la Superintendencia necesita cambios de esquema trazables; además controlo los índices y restricciones exactos.
- **Consecuencias y trade-offs:** escribo SQL a mano; a cambio, si entidad y esquema divergen, la aplicación falla al arrancar en lugar de corromper datos.
- **Dónde se ve:** `backend/src/main/resources/db/migration/`.

### D-04 Dinero como enteros (`BIGINT` / `long`)
- **Tema:** datos
- **Contexto:** los montos son pesos colombianos enteros y el GMF se redondea al peso hacia arriba.
- **Alternativas consideradas:**
  - *`DECIMAL` / `BigDecimal`:* exacto, pero innecesario sin centavos y más verboso.
  - *`DOUBLE`:* descartado, porque introduce errores de redondeo en dinero.
  - *`BIGINT` / `long` (elegida).*
- **Decisión:** saldo, monto y GMF como `BIGINT` en la base y `long` en Java.
- **Por qué:** el peso no tiene fracciones en este contexto; la aritmética entera es exacta y el GMF se calcula como `(monto*4 + 999) / 1000`.
- **Consecuencias y trade-offs:** si algún día se manejan centavos o divisas, hay que migrar a `DECIMAL`.
- **Dónde se ve:** `V1__esquema_cuentas_transferencias.sql`.

### D-05 Registrar todos los intentos en una sola tabla, sin FK a cuenta
- **Tema:** datos
- **Contexto:** toda solicitud con formato válido debe quedar registrada, aprobada o rechazada, con su motivo, por cinco años; incluso las que tienen destino inexistente.
- **Alternativas consideradas:**
  - *Tabla de transferencias con FK más una tabla aparte de intentos rechazados:* integridad referencial, pero duplica estructura y consultas.
  - *Una tabla `transferencia` con `estado` y `motivo`, sin FK (elegida).*
- **Decisión:** `transferencia` guarda EXITOSA y RECHAZADA; `cuenta_origen` y `cuenta_destino` no tienen FK.
- **Por qué:** una FK impediría registrar el intento con `CUENTA_INEXISTENTE`.
- **Consecuencias y trade-offs:** la integridad de las cuentas la garantiza el servicio y no la base; los listados deben filtrar por estado cuando corresponda.
- **Dónde se ve:** `V1__esquema_cuentas_transferencias.sql`.

### D-06 Restricciones en la base como segunda barrera
- **Tema:** seguridad
- **Contexto:** una cuenta puede recibir solicitudes simultáneas desde la app y el portal; un error en el servicio no debe poder dejar saldos negativos ni duplicados.
- **Alternativas consideradas:**
  - *Validar solo en el servicio:* menos restricciones, pero un bug o una carrera llegan directo a los datos.
  - *Validar en el servicio y además restringir en la base (elegida).*
- **Decisión:** `CHECK (saldo >= 0)`, CHECK de tipo, estado y monto, y `UNIQUE (cliente_id, idempotency_key)`.
- **Por qué:** defensa en profundidad en datos financieros; la unicidad de la clave de idempotencia es la base para evitar duplicados como los del incidente.
- **Consecuencias y trade-offs:** el servicio debe traducir estas violaciones a respuestas de negocio en lugar de devolver un 500.
- **Dónde se ve:** `V1__esquema_cuentas_transferencias.sql`, `EsquemaYSemillaTest`.

### D-07 Identificador UUID y fecha en UTC
- **Tema:** diseño
- **Contexto:** el id de la transferencia aparecerá en respuestas y en la futura consulta del comprobante; las fechas alimentan el límite diario.
- **Alternativas consideradas:**
  - *Id autoincremental:* simple, pero enumerable (permite adivinar ids de terceros).
  - *UUID (elegido).*
  - *Fecha en hora local:* fácil de leer, pero ambigua y frágil ante cambios de zona.
  - *Fecha en UTC (elegida).*
- **Decisión:** `id VARCHAR(36)` con UUID y `fecha TIMESTAMP(3)` en UTC.
- **Por qué:** un id no adivinable reduce el riesgo de acceso indebido; UTC es inequívoco y el día de Colombia se calcula al consultar (S-02).
- **Consecuencias y trade-offs:** el UUID ocupa más espacio en los índices que un entero.
- **Dónde se ve:** `V1__esquema_cuentas_transferencias.sql`.

### D-08 Índices por cuenta y fecha
- **Tema:** rendimiento
- **Contexto:** la recaudadora 0012000017 recibe unas 1.700 transferencias al día y acumula 1,8 millones en tres años; el GET de la versión actual tardó más de 10 s (líneas 05, 14 y 23 del registro).
- **Alternativas consideradas:**
  - *Índice solo por cuenta:* ayuda al filtro, pero obliga a ordenar todas las filas de la cuenta.
  - *Índices compuestos `(cuenta_origen, fecha, id)` y `(cuenta_destino, fecha, id)` (elegida).*
- **Decisión:** dos índices compuestos, uno por cada sentido.
- **Por qué:** permiten paginar por cursor y sumar el límite diario sin recorrer toda la tabla.
- **Consecuencias y trade-offs:** cada inserción mantiene dos índices adicionales; es un costo aceptable frente a la lectura.
- **Dónde se ve:** `V1__esquema_cuentas_transferencias.sql`.

### D-09 Base de pruebas limpia en cada ejecución
- **Tema:** pruebas
- **Contexto:** las pruebas modifican saldos; si la base de pruebas conserva el estado de ejecuciones anteriores, los resultados no son repetibles.
- **Alternativas consideradas:**
  - *Borrar el archivo a mano o con `mvn clean`:* fácil de olvidar.
  - *Usar H2 en memoria solo para pruebas:* aislado, pero se aleja del modo archivo que usa la aplicación.
  - *Flyway `clean` + `migrate` al iniciar el contexto de pruebas (elegida).*
- **Decisión:** `BaseDatosLimpiaConfig` reconstruye el esquema y la semilla; las pruebas que escriben usan `@Transactional` para revertir sus cambios.
- **Por qué:** pruebas deterministas con la semilla original y el mismo modo de persistencia que la aplicación.
- **Consecuencias y trade-offs:** `clean` está habilitado solo en el perfil `test`, nunca en la configuración principal.
- **Dónde se ve:** `BaseDatosLimpiaConfig.java`, `application-test.yml`.

### D-10 Arquitectura hexagonal (puertos y adaptadores) en el backend
- **Tema:** arquitectura
- **Contexto:** la versión actual se reescribe porque "es difícil de mantener" (sección 2). El corte debe quedar listo para que un desarrollador junior lo extienda (Parte 3). Las reglas de negocio (GMF, límite diario, estados de cuenta, idempotencia) son el núcleo, deben probarse con casos límite y no pueden depender del framework. Además, la base es H2 de forma provisional (D-02) y se espera migrar a un motor de producción.
- **Alternativas consideradas:**
  - *Capas clásicas (controller → service → repository con JPA):* es lo más conocido en Spring y lo que menos código pide. En contra: el servicio depende de entidades JPA y de `@Transactional`, las reglas quedan mezcladas con la persistencia, y probarlas exige levantar Spring y la base. Es el patrón que suele terminar como la versión "difícil de mantener".
  - *Clean Architecture completa (entidades, interactores, presenters, view models, gateways):* aísla igual o más, pero agrega un mapeo y un presenter por caso de uso. Para dos endpoints y dos entidades es ceremonia que no aporta y que hay que defender sin ayuda en la sustentación.
  - *Vertical slices (un paquete por funcionalidad con todo adentro):* agrupa bien por caso de uso y facilita agregar otro, pero no impone dirección en las dependencias; con un solo corte, la separación por funcionalidad todavía no aporta.
  - *Microservicios o CQRS con modelos de lectura separados:* descartados. El enunciado pide un solo corte vertical, y separar lectura y escritura duplica modelos sin necesidad: el GET lento se resuelve con índices y cursor (D-08).
  - *Hexagonal, puertos y adaptadores (elegida).*
- **Decisión:** tres paquetes con dependencias hacia adentro:
  - `dominio`: modelo y reglas puras, por ejemplo `Cuenta`, `Transferencia` y `ReglasTransferencia`.
  - `aplicacion`: casos de uso. Los puertos de entrada son `*UseCase`, los de salida son `*RepositorioPort`, y los servicios Java puros los implementan.
  - `infraestructura`: adaptadores REST y JPA, más la configuración de Spring.

  Los servicios se ensamblan a mano en `CasosDeUsoConfig`. La transacción la abre el decorador `TransaccionalRealizarTransferencia`, no una anotación en el servicio.
- **Por qué:** las reglas de dinero son lo que más cambia y lo más caro de equivocar. Con esta separación se prueban sin Spring ni base (`ReglasDominioTest`), y cambiar H2 por MariaDB o PostgreSQL toca solo el adaptador de persistencia. Además, los puertos le dan al junior un camino fijo para extender el corte: puerto de entrada → servicio → método en el puerto de salida → adaptador → controlador (GUIA-EXTENSION.md).
- **Consecuencias y trade-offs:** gano reglas aisladas y testeables, un motor de base reemplazable y un punto único de transacción y bloqueo. A cambio escribo más archivos y hago mapeos entidad ↔ modelo en los adaptadores (`CuentaPersistenciaAdapter`, `TransferenciaPersistenciaAdapter`), con más indirección para dos endpoints. No uso Clean Architecture completa: los DTO de respuesta se construyen desde el modelo de dominio con fábricas estáticas `de(...)` (`Respuestas.java`), sin presenters. Deuda: la regla "`dominio` y `aplicacion` no importan Spring ni JPA" se cumple hoy por convención. Una prueba con ArchUnit la volvería verificable (ver *Si tuviera más tiempo*).
- **Dónde se ve:** `backend/src/main/java/co/bancoandino/transferencias/{dominio,aplicacion,infraestructura}/`, `CasosDeUsoConfig.java`, `TransaccionalRealizarTransferencia.java`.

### D-11 Autenticación OAuth2 con JWT junto con `X-Cliente-Id`: cada transacción identificada por usuario
- **Tema:** seguridad
- **Contexto:** el contrato del enunciado identifica al cliente con la cabecera `X-Cliente-Id` "simulada; no hay proveedor de identidad". Pero el banco está vigilado por la Superintendencia y **cada transferencia, aprobada o rechazada, se conserva cinco años como registro del intento**. Ese registro solo sirve si responde con certeza *quién* hizo cada operación. Una cabecera que el propio cliente escribe no lo garantiza: cualquiera puede enviar `X-Cliente-Id: C-233` y operar a nombre de otra persona. Con eso se pierden el no repudio, la trazabilidad de las reclamaciones (como las del incidente del 3 de noviembre) y la verificación de que la cuenta origen pertenece a quien la mueve.
- **Alternativas consideradas:**
  - **Solo `X-Cliente-Id`, como dice el contrato:** es lo más rápido, pero la identidad no se verifica y cualquiera puede suplantar a otro cliente.
  - **Solo JWT y quitar la cabecera:** es más limpio, pero rompe el contrato del enunciado y los clientes existentes.
  - **Sesión con cookie:** exige protección CSRF y estado en el servidor, lo que no encaja con app y portal consumiendo la misma API.
  - **IdP real (Keycloak o Entra ID):** es lo correcto en producción, pero requiere infraestructura que no cabe en 120 minutos.
- **Decisión:** **OAuth2 Resource Server con JWT** (Spring Security), **sin quitar `X-Cliente-Id`**:
  - Toda petición exige `Authorization: Bearer <jwt>`. El servidor valida la firma, la expiración y el emisor; si alguno falla, responde 401 `NO_AUTENTICADO`.
  - El `sub` del token es el cliente autenticado y **debe coincidir con `X-Cliente-Id`**; si no coincide, responde 403 `NO_AUTORIZADO`. El token prueba quién es el usuario y la cabecera, exigida por el contrato, declara en nombre de quién opera. Mientras haya un usuario por cliente deben ser iguales; más adelante, la comparación sirve de punto para la delegación (un usuario de empresa que opera la cuenta de su empresa).
  - El `clienteId` verificado es el que llega al caso de uso y queda guardado en `transferencia.cliente_id` y en el log de cada operación. **Toda transacción queda atribuida a una identidad autenticada.**
  - En desarrollo, `POST /auth/token` emite tokens HS256 de 15 minutos y reemplaza al IdP. Se activa con `app.jwt.emisor-dev=true` y el secreto se lee de `APP_JWT_SECRETO`.
  - En la web, el token vive **solo en memoria** (un signal), nunca en `localStorage` ni en `sessionStorage`. El interceptor agrega `Authorization` y `X-Cliente-Id` a cada llamada a la API.
- **Por qué:** identificar cada transacción con un usuario verificado es un requisito de negocio y regulatorio, no un detalle técnico. Sin eso, el registro de cinco años no prueba nada y la regla "la cuenta origen debe pertenecer al cliente" (403) se puede evadir cambiando una cabecera. Mantener `X-Cliente-Id` respeta el contrato pedido y agrega una segunda verificación.
- **Consecuencias y trade-offs:**
  - El emisor de desarrollo no pide contraseña. **Nunca debe habilitarse fuera de local**; en producción se apaga y se configura `issuer-uri` del IdP con RS256 y PKCE en la web (RIESGOS R-02).
  - HS256 usa un secreto compartido: sirve para un solo servicio, pero en producción conviene una firma asimétrica (RS256) con las claves publicadas por el IdP (JWKS).
  - Un token en memoria se pierde al recargar la página; la web pide uno nuevo al iniciar.
  - Sin refresh token: cuando el token expira a los 15 minutos, hay que volver a autenticarse.
- **Dónde se ve:** `SeguridadConfig.java` (cadena de filtros, validación del JWT, filtro `ClienteCoincideConToken`, CORS), `TokenDesarrolloController.java`, `application.yml` (`app.jwt.*`), `frontend/src/app/core/session/sesion-cliente.ts`, `core/interceptors/cliente-id.interceptor.ts`. Pruebas: `sinTokenResponde401AunqueTraigaLaCabecera`, `tokenDeOtroClienteQueLaCabeceraResponde403`, `tokenValidoSinCabeceraResponde401`, `emisorDeDesarrolloEntregaUnTokenQueLaApiAcepta`; en la web, `transferir.spec.ts` verifica que se envían `Authorization` y `X-Cliente-Id`.

### D-12 Concurrencia: bloqueo pesimista de las dos cuentas en orden fijo
- **Tema:** concurrencia
- **Contexto:** una misma cuenta recibe solicitudes simultáneas desde la app y el portal. Dos débitos concurrentes no pueden dejar el saldo negativo ni pasarse del límite diario.
- **Alternativas consideradas:**
  - **Bloqueo optimista con `@Version`:** no bloquea, pero bajo contención (la recaudadora) produce muchos conflictos que hay que reintentar.
  - **`UPDATE … SET saldo = saldo - ? WHERE saldo >= ?` atómico:** es rápido, pero no cubre el límite diario, que depende de la suma de otras filas.
  - **Bloqueo pesimista `SELECT … FOR UPDATE`:** serializa las operaciones sobre la misma cuenta.
- **Decisión:** bloqueo pesimista de origen y destino **ordenados por número de cuenta**, dentro de una sola transacción, con `LOCK_TIMEOUT` acotado.
- **Por qué:** es correcto por construcción para el saldo y el límite diario. El orden fijo evita deadlocks (A→B y B→A al mismo tiempo).
- **Consecuencias y trade-offs:** serializa las transferencias que tocan la recaudadora (RIESGOS R-01). Medido: p95 del POST de 190 ms con 20 concurrentes hacia ella.
- **Dónde se ve:** `CuentaJpaRepository` (`@Lock(PESSIMISTIC_WRITE)`), `CuentaPersistenciaAdapter`, `TransaccionalRealizarTransferencia`, `ConcurrenciaTest`.

### D-13 Idempotencia con `Idempotency-Key`, verificada después de bloquear
- **Tema:** seguridad
- **Contexto:** el incidente del 3 de noviembre fue un reintento que duplicó el débito.
- **Alternativas consideradas:**
  - **Detectar duplicados por (origen, destino, monto) en una ventana de tiempo:** bloquearía transferencias legítimas e iguales, como pagar dos facturas del mismo valor.
  - **Clave en caché:** se pierde al reiniciar y no comparte transacción con el débito.
  - **Clave en la propia fila con `UNIQUE (cliente_id, idempotency_key)`.**
- **Decisión:** cabecera opcional `Idempotency-Key`, generada por la web una vez por operación y reutilizada en los reintentos. Se revisa **después** de bloquear las cuentas: una repetición devuelve la respuesta original (201 o 422) con `saldo_origen_despues`, sin volver a debitar. Si dos repeticiones llegan a la vez y la restricción `UNIQUE` las detiene, la segunda recibe 409.
- **Por qué:** es duradero, atómico con el débito y no confunde operaciones legítimas.
- **Consecuencias y trade-offs:** la clave no expira (RIESGOS R-08). Si un cliente no envía la clave, no tiene protección: la web siempre la envía.
- **Dónde se ve:** `RealizarTransferenciaService`, `V1` (restricción `UNIQUE`), `transferir.ts` (`pendiente`), pruebas de idempotencia en serie y en paralelo.

### D-14 Rechazos como resultado (commit), no como excepción (rollback)
- **Tema:** diseño
- **Contexto:** todo intento con formato válido debe quedar registrado con su motivo, también los rechazados.
- **Alternativas consideradas:**
  - **Lanzar una excepción de negocio:** la transacción se revierte y el intento se pierde.
  - **Registrar el intento en una transacción aparte:** son dos escrituras y pueden quedar inconsistentes.
- **Decisión:** el servicio devuelve una `Transferencia` con estado RECHAZADA y su motivo, que se guarda en la misma transacción; el controlador responde 422. Solo un error de formato (400) no se registra.
- **Por qué:** cumple la retención de cinco años sin transacciones anidadas.
- **Consecuencias y trade-offs:** la tabla crece también con los rechazos (RIESGOS R-04).
- **Dónde se ve:** `RealizarTransferenciaService`, `TransferenciaController`, `todoRechazoQuedaRegistradoConSuMotivo`.

### D-15 Listado: paginación keyset con `UNION ALL` y cursor opaco
- **Tema:** rendimiento
- **Contexto:** el GET sin paginar fue el factor que permitió el incidente (más de 10 s para la recaudadora).
- **Alternativas consideradas:**
  - **`OFFSET`/`LIMIT`:** se vuelve más lento con cada página y repite o salta elementos si llegan transferencias nuevas mientras se pagina.
  - **Un solo `WHERE origen = ? OR destino = ?`:** el `OR` impide usar bien los índices.
- **Decisión:**
  - Se unen con `UNION ALL` dos consultas indexadas, enviadas y recibidas, cada una con su condición de cursor `(fecha, id) < (?, ?)` y su `LIMIT`.
  - El orden es `fecha DESC, id DESC`, con `limite` entre 1 y 50 (20 por defecto).
  - El cursor es un Base64 opaco.
- **Por qué:** el costo de cada página es constante sin importar el volumen, y no se repiten elementos.
- **Consecuencias y trade-offs:**
  - No se puede saltar a la página N.
  - El cursor es opaco pero no está firmado: un cursor manipulado solo cambia el punto de inicio y la propiedad de la cuenta se verifica siempre.
- **Dónde se ve:** `TransferenciaPersistenciaAdapter`, `CursorCodec`, `paginaPorCursorSinRepetirElementos`.

### D-16 Códigos de error: 400 / 401 / 403 / 409 / 422
- **Tema:** API
- **Contexto:** el contrato define 400, 403 y 422; faltaban los casos de autenticación y de concurrencia.
- **Decisión:**
  - **400:** formato inválido; no se registra el intento.
  - **401:** falta el token o la cabecera, o no son válidos.
  - **403:** el origen es ajeno **o no existe**; no se revela cuál de los dos, para no permitir descubrir cuentas. El intento se registra como `ORIGEN_NO_AUTORIZADO` y no aparece en el listado del dueño.
  - **409:** dos solicitudes con la misma clave de idempotencia al mismo tiempo.
  - **422:** rechazo de negocio.
  - **500:** sin detalles internos.
  - Todos con cuerpo `{codigo, mensaje}`.
- **Por qué:** cada código le dice al cliente qué hacer. Un 422 no se reintenta. Un 409 o un 5xx se reintentan con la misma clave. Un 401 pide volver a autenticarse.
- **Dónde se ve:** `ManejadorErrores`, `SeguridadConfig`, `transferir.ts` (`manejarError`).

## Qué probé y qué no

### Qué probé
Todo corre con el **comando único `npm test`** desde la raíz (66 pruebas en verde).

**Backend: 56 pruebas (JUnit 5 + MockMvc sobre H2 en archivo de prueba)**
- **Reglas de dominio** (`ReglasDominioTest`, 10): GMF 4×1000 redondeado hacia arriba (200.000 → 800; 1.000.001 → 4.001; 12.500.000 → 50.000), cuenta exenta, qué puede hacer cada estado de cuenta, débito y enmascarado.
- **Esquema y semilla** (`EsquemaYSemillaTest`, 4): las 6 cuentas de 4.1 y las restricciones `CHECK` y `UNIQUE`.
- **API con las cuentas semilla y sus casos límite** (`TransferenciaApiTest`, 39):
  - Éxito: débito de monto más GMF y crédito solo del monto.
  - Saldo exacto de Andrés, que queda en 0, y el caso que falla por 1 peso de GMF.
  - Laura, exenta, transfiere todo su saldo.
  - Límite diario: el tope exacto pasa y la suma de varias transferencias se rechaza.
  - Cuenta embargada: recibe pero no debita. Cuenta inactiva: ni debita ni recibe.
  - Misma cuenta y destino inexistente.
  - Todo rechazo queda registrado.
  - 403 por origen ajeno o inexistente.
  - 9 casos de formato inválido: responden 400 y no se registran.
  - Bordes 1.000 y 5.000.000, y 60 caracteres con tildes.
  - Idempotencia.
  - Listado paginado sin repetir elementos, con contraparte enmascarada, sin mostrar al dueño los intentos no autorizados de terceros, y con su propio 403.
  - **Seguridad JWT:** sin token → 401; token de otro cliente que la cabecera → 403; token sin cabecera → 401; token emitido → aceptado; token alterado → 401.
- **Concurrencia** (`ConcurrenciaTest`, 2): 10 solicitudes simultáneas de 200.000 sobre 1.004.000 → exactamente 5 exitosas y saldo 0, nunca negativo. Misma clave de idempotencia en paralelo → un solo débito.
- **Arranque** de la aplicación con el perfil de prueba (1).

**Frontend: 10 pruebas (Vitest + jsdom + HttpTestingController)**
- GMF del lado del cliente con los mismos casos que el servidor; vista previa del GMF y del total.
- **Éxito:** se envían `Authorization`, `X-Cliente-Id` e `Idempotency-Key`; el cuerpo es correcto, se muestra el resultado, se limpia el formulario y se recarga el listado.
- **Rechazo 422:** el motivo se muestra en lenguaje claro.
- **Error de red:** el resultado se informa como incierto y el reintento usa **la misma clave**.
- **Regresión del incidente:** POST 201 y luego GET 504 → se informa éxito y el aviso del listado sale aparte.
- **Validaciones** iguales a las del servidor: 9 dígitos, misma cuenta, 999, 5.000.001, y `aria-invalid`.
- **SEG-14:** aviso a los 100 s y borrado de los datos a los 120 s, con temporizadores simulados.
- **Accesibilidad automática con axe-core** (WCAG 2.0, 2.1 y 2.2 A/AA): sin violaciones.

**Rendimiento** (`npm run perf`, 400 solicitudes con 20 concurrentes, en mi equipo, H2 en archivo, 07/12/2026)
- `GET /cuentas/0012000017/transferencias`: p50 11,1 ms · **p95 38,5 ms** (umbral 300) · máx. 145 ms.
- `POST /transferencias` (todas hacia la recaudadora, peor caso de bloqueo): p50 26,0 ms · **p95 190,0 ms** (umbral 500) · máx. 473 ms · sin errores 5xx.

**Manual:** flujo completo en el navegador con `ng serve` y el backend arrancado.

### Qué no probé y por qué
- **Volumen real:** la tabla tenía cientos de filas, no los 1,8 millones de la recaudadora. El diseño lo soporta (índice `(cuenta_destino, fecha, id)` y paginación keyset), pero no lo medí.
- **Contraste de color automático:** jsdom no calcula estilos, así que desactivé esa regla de axe. Escogí la paleta del SCSS para cumplir AA, pero no la medí con una herramienta.
- **Navegadores reales** (Chrome, Edge y Firefox), **móvil** y **lector de pantalla** (NVDA o VoiceOver): no hubo tiempo para pruebas manuales ni end-to-end con Playwright.
- **Motor de producción:** no corrí la suite contra MariaDB o PostgreSQL, solo contra H2 en modo compatibilidad.
- **Límite diario en el cambio de día de Bogotá** (23:59 → 00:00) con un `Clock` fijo: el código lo soporta (`Clock` inyectado), pero falta la prueba (RIESGOS R-05).
- **Expiración del JWT** y **IdP real:** solo probé con el emisor de desarrollo.
- **Carga sostenida:** solo medí ráfagas de 400 solicitudes, no minutos de carga ni con varias instancias.

## Lo que dejé fuera y por qué
- **BFF (Backend for Frontend):** la SPA guarda el JWT en memoria y llama directo a la API. Lo más seguro para un banco es un BFF que haga el flujo OAuth con el IdP y entregue al navegador solo una cookie `HttpOnly; Secure; SameSite`. Lo dejé fuera porque agrega otro servicio y obliga a proteger contra CSRF; lo mitigo con el token solo en memoria, vigencia de 15 minutos y CORS restringido.
- **IdP real:** uso un emisor de tokens de desarrollo (D-11).
- **Comprobante:** solo está la guía (GUIA-EXTENSION.md).

## Si tuviera más tiempo
- Sembrar 1,8 millones de transferencias para 0012000017 y repetir `npm run perf`, comparando el plan de ejecución.
- Correr la suite contra MariaDB con Testcontainers.
- BFF con un IdP real (OIDC + PKCE) y refresh token.
- **Capa intermedia (API Gateway + microservicios) para varios canales.** Si se decide una **segunda aplicación cliente (app móvil)** y una **interfaz administrativa para soporte y control de solicitudes**, montaría delante del núcleo:
  - un **API Gateway**, para centralizar la autenticación JWT, el rate limiting, el registro de auditoría y la correlación de `requestId`;
  - un **BFF por canal** (web, móvil, administración), que adapte respuestas y tokens a cada cliente sin duplicar reglas;
  - **microservicios por capacidad**: transferencias (el núcleo hexagonal actual), consulta y comprobantes, y **soporte y back-office**. Este último permitiría buscar intentos por cliente y cuenta, ver el motivo de rechazo, revertir duplicados como los del incidente y bloquear cuentas, con un rol `SOPORTE` en el token y cada acción auditada con el usuario que la hizo, siguiendo D-11.

- **Servicio de autenticación independiente (servidor de autorización).** Hoy el mismo backend emite los tokens (`POST /auth/token`) y los valida. Así un solo servicio **autentica y autoriza**, y conoce el secreto con el que se firman los tokens. Lo separaría en un servicio dedicado: un IdP como Keycloak o Entra ID, o Spring Authorization Server.
  - **Responsabilidades de ese servicio:** iniciar sesión (con MFA para operaciones monetarias), emitir tokens de acceso de vida corta y tokens de refresco con rotación, revocar tokens y cerrar sesión, y publicar sus claves públicas (JWKS) para la firma RS256.
  - **Los demás servicios** (transferencias, soporte, BFF) solo serían servidores de recursos: **validan** la firma con la clave pública y **autorizan** según `sub`, `scope` y roles. **Nunca emiten tokens ni conocen secretos de firma.** Si uno se ve comprometido, no puede fabricar tokens.
  - **Ventajas:**
    - una sola identidad para web, app móvil y administración;
    - sesiones y revocación centralizadas;
    - auditoría de accesos en un solo lugar;
    - el servicio de transferencias se concentra en el negocio.
  - **Cómo se migra desde el corte actual:** se apaga `app.jwt.emisor-dev`, se borra `TokenDesarrolloController` y en `SeguridadConfig` el decodificador HS256 se cambia por `spring.security.oauth2.resourceserver.jwt.issuer-uri`. Los controladores y la regla de que el `sub` coincida con `X-Cliente-Id` (D-11) no cambian.

  La arquitectura hexagonal actual lo facilita: los casos de uso ya son independientes de HTTP y solo habría que agregar adaptadores de entrada nuevos.
- Prueba de arquitectura con ArchUnit que falle si `dominio` o `aplicacion` importan `org.springframework` o `jakarta.persistence` (D-10).
