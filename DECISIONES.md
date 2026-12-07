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

## Qué probé y qué no

## Lo que dejé fuera y por qué

## Si tuviera más tiempo
