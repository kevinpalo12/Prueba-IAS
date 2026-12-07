-- Cuentas semilla del enunciado (sección 4.1).
INSERT INTO cuenta (numero, cliente_id, titular, tipo, estado, saldo, exenta_gmf) VALUES
    ('0012000017', 'C-233', 'Acueducto Metropolitano S.A. E.S.P.', 'CORRIENTE', 'ACTIVA',    482150300, FALSE),
    ('0012000025', 'C-104', 'Laura Restrepo Gil',                  'AHORROS',   'ACTIVA',      2000000, TRUE),
    ('0012000033', 'C-118', 'Andrés Felipe Mejía Soto',            'AHORROS',   'ACTIVA',      1004000, FALSE),
    ('0012000041', 'C-150', 'Ferretería El Tornillo S.A.S.',       'CORRIENTE', 'INACTIVA',     350000, FALSE),
    ('0012000058', 'C-104', 'Laura Restrepo Gil',                  'AHORROS',   'EMBARGADA',   7800000, FALSE),
    ('0012004410', 'C-301', 'Tubos y Válvulas del Valle S.A.S.',   'CORRIENTE', 'ACTIVA',     15000000, FALSE);
