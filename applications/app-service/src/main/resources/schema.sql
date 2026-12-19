CREATE TABLE IF NOT EXISTS cuentas (
    id VARCHAR(20) PRIMARY KEY,
    cliente_id VARCHAR(30) NOT NULL,
    numero CHAR(10) NOT NULL UNIQUE,
    tipo VARCHAR(20) NOT NULL,
    estado VARCHAR(20) NOT NULL,
    saldo BIGINT NOT NULL CHECK (saldo >= 0),
    exenta_gmf BOOLEAN NOT NULL DEFAULT FALSE,
    usado_exento_mes BIGINT NOT NULL DEFAULT 0,
    mes_exento VARCHAR(7) NOT NULL DEFAULT '2026-11'
);
CREATE TABLE IF NOT EXISTS transferencias (
    id VARCHAR(40) PRIMARY KEY,
    origen_id VARCHAR(20) NOT NULL REFERENCES cuentas(id),
    destino_id VARCHAR(20) NOT NULL REFERENCES cuentas(id),
    monto BIGINT NOT NULL,
    gmf BIGINT NOT NULL,
    descripcion VARCHAR(60),
    fecha TIMESTAMP NOT NULL,
    estado VARCHAR(20) NOT NULL,
    history_key VARCHAR(80)
);
ALTER TABLE transferencias ADD COLUMN IF NOT EXISTS history_key VARCHAR(80);
CREATE TABLE IF NOT EXISTS idempotencia (
    clave VARCHAR(36) PRIMARY KEY,
    hash_solicitud CHAR(64) NOT NULL,
    respuesta_id VARCHAR(40),
    respuesta_fecha TIMESTAMP,
    respuesta_monto BIGINT,
    respuesta_gmf BIGINT,
    respuesta_total BIGINT,
    creado_en TIMESTAMP NOT NULL
);
INSERT INTO cuentas (id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, usado_exento_mes, mes_exento)
SELECT 'C-001', 'CLI-01', '4012345678', 'ahorros', 'activa', 2004000, TRUE, 17500000, FORMATDATETIME(CURRENT_TIMESTAMP, 'yyyy-MM') WHERE NOT EXISTS (SELECT 1 FROM cuentas WHERE id = 'C-001');
INSERT INTO cuentas (id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, usado_exento_mes, mes_exento)
SELECT 'C-002', 'CLI-01', '4012349911', 'corriente', 'activa', 35000000, FALSE, 0, FORMATDATETIME(CURRENT_TIMESTAMP, 'yyyy-MM') WHERE NOT EXISTS (SELECT 1 FROM cuentas WHERE id = 'C-002');
INSERT INTO cuentas (id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, usado_exento_mes, mes_exento)
SELECT 'C-003', 'CLI-02', '4098761234', 'ahorros', 'activa', 850000, TRUE, 0, FORMATDATETIME(CURRENT_TIMESTAMP, 'yyyy-MM') WHERE NOT EXISTS (SELECT 1 FROM cuentas WHERE id = 'C-003');
INSERT INTO cuentas (id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, usado_exento_mes, mes_exento)
SELECT 'C-004', 'CLI-03', '4055512340', 'ahorros', 'bloqueada', 1200000, FALSE, 0, FORMATDATETIME(CURRENT_TIMESTAMP, 'yyyy-MM') WHERE NOT EXISTS (SELECT 1 FROM cuentas WHERE id = 'C-004');
INSERT INTO cuentas (id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, usado_exento_mes, mes_exento)
SELECT 'C-005', 'CLI-04', '7000123456', 'empresarial', 'activa', 912400000, FALSE, 0, FORMATDATETIME(CURRENT_TIMESTAMP, 'yyyy-MM') WHERE NOT EXISTS (SELECT 1 FROM cuentas WHERE id = 'C-005');
INSERT INTO transferencias (id, origen_id, destino_id, monto, gmf, descripcion, fecha, estado)
SELECT 'T-0001', 'C-005', 'C-003', 3200000, 12800, 'Nómina octubre', TIMESTAMP '2026-11-03 08:14:00', 'APLICADA' WHERE NOT EXISTS (SELECT 1 FROM transferencias WHERE id = 'T-0001');
INSERT INTO transferencias (id, origen_id, destino_id, monto, gmf, descripcion, fecha, estado)
SELECT 'T-0002', 'C-001', 'C-003', 120000, 0, 'Mercado', TIMESTAMP '2026-11-10 19:02:00', 'APLICADA' WHERE NOT EXISTS (SELECT 1 FROM transferencias WHERE id = 'T-0002');
INSERT INTO transferencias (id, origen_id, destino_id, monto, gmf, descripcion, fecha, estado)
SELECT 'T-0003', 'C-002', 'C-001', 500000, 0, 'Traslado propio', TIMESTAMP '2026-11-12 23:40:00', 'APLICADA' WHERE NOT EXISTS (SELECT 1 FROM transferencias WHERE id = 'T-0003');
UPDATE transferencias
SET history_key = FORMATDATETIME(fecha, 'yyyyMMddHHmmssSSSSSS') || '|' || id
WHERE history_key IS NULL;
CREATE INDEX IF NOT EXISTS ix_transferencias_origen_history_key ON transferencias(origen_id, history_key DESC);
CREATE INDEX IF NOT EXISTS ix_transferencias_destino_history_key ON transferencias(destino_id, history_key DESC);