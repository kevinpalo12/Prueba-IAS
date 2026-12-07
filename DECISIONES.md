# Registro de decisiones — DS-FS-20261119-277b
Inicio: 15:52 · Fin de la Parte 1: <hora> · Fin: <hora>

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

## Qué probé y qué no

## Lo que dejé fuera y por qué

## Si tuviera más tiempo
- Prueba de arquitectura con ArchUnit que falle si `dominio` o `aplicacion` importan `org.springframework` o `jakarta.persistence` (D-10).
