-- Cuentas del banco. Los montos son enteros en pesos colombianos (sin decimales).
CREATE TABLE cuenta (
    numero      VARCHAR(10)  NOT NULL,
    cliente_id  VARCHAR(10)  NOT NULL,
    titular     VARCHAR(120) NOT NULL,
    tipo        VARCHAR(20)  NOT NULL,
    estado      VARCHAR(10)  NOT NULL,
    saldo       BIGINT       NOT NULL,
    exenta_gmf  BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_cuenta PRIMARY KEY (numero),
    CONSTRAINT ck_cuenta_tipo   CHECK (tipo IN ('AHORROS', 'CORRIENTE')),
    CONSTRAINT ck_cuenta_estado CHECK (estado IN ('ACTIVA', 'EMBARGADA', 'INACTIVA')),
    -- Defensa en profundidad: aunque el servicio valida el saldo, la base nunca acepta saldos negativos.
    CONSTRAINT ck_cuenta_saldo  CHECK (saldo >= 0)
);

CREATE INDEX ix_cuenta_cliente ON cuenta (cliente_id);

-- Intentos de transferencia: aprobados y rechazados (se conservan 5 años).
-- cuenta_origen / cuenta_destino no tienen FK a propósito: también se registran
-- intentos con cuentas inexistentes (CUENTA_INEXISTENTE) o ajenas.
CREATE TABLE transferencia (
    id                    VARCHAR(36)  NOT NULL,
    cliente_id            VARCHAR(10)  NOT NULL,
    cuenta_origen         VARCHAR(10)  NOT NULL,
    cuenta_destino        VARCHAR(10)  NOT NULL,
    monto                 BIGINT       NOT NULL,
    gmf                   BIGINT       NOT NULL DEFAULT 0,
    descripcion           VARCHAR(60),
    estado                VARCHAR(10)  NOT NULL,
    motivo                VARCHAR(30),
    fecha                 TIMESTAMP(3) NOT NULL,   -- instante en UTC
    idempotency_key       VARCHAR(64),
    saldo_origen_despues  BIGINT,                  -- saldo resultante: permite repetir la respuesta original ante un reintento
    CONSTRAINT pk_transferencia PRIMARY KEY (id),
    CONSTRAINT ck_transferencia_estado CHECK (estado IN ('EXITOSA', 'RECHAZADA')),
    CONSTRAINT ck_transferencia_monto  CHECK (monto > 0 AND gmf >= 0),
    -- Una misma clave de idempotencia del mismo cliente solo puede producir un intento.
    CONSTRAINT uk_transferencia_idempotencia UNIQUE (cliente_id, idempotency_key)
);

-- Listado por cuenta ordenado por fecha (keyset) y suma del límite diario:
-- evita recorrer toda la tabla en cuentas de alto volumen (recaudadora: ~1,8 M filas en 3 años).
CREATE INDEX ix_transferencia_origen_fecha  ON transferencia (cuenta_origen, fecha, id);
CREATE INDEX ix_transferencia_destino_fecha ON transferencia (cuenta_destino, fecha, id);
