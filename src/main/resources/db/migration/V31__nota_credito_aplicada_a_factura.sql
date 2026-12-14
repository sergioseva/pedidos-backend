-- La factura (de la misma cuenta) de cuyo pago se descuenta una nota de credito: esa factura sale
-- de Caja, y genera su Gasto si es de COMPRA, por su monto menos sus notas (ver
-- FacturaService.aplicarNotaCredito). Hasta aca fa_aplicada (V22) era solo un tilde manual que no
-- decia a que pago, y Caja restaba el monto completo de la factura pagada.
--
-- Las notas viejas con fa_aplicada = 1 quedan asi, sin factura: no se puede adivinar a cual
-- pago se aplicaron, se elige desde la pantalla de facturas.
--
-- Mismo chequeo de information_schema que V19/V22: ddl-auto=update puede haber creado la columna
-- antes de que esta migracion corra.

DROP PROCEDURE IF EXISTS pedidos_nota_credito_aplicada;

CREATE PROCEDURE pedidos_nota_credito_aplicada()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 'fa_factura'
                   AND COLUMN_NAME = 'fa_aplicada_a_fa') THEN
    ALTER TABLE fa_factura ADD COLUMN fa_aplicada_a_fa INT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 'fa_factura'
                   AND INDEX_NAME = 'idx_fa_aplicada_a_fa') THEN
    CREATE INDEX idx_fa_aplicada_a_fa ON fa_factura (fa_aplicada_a_fa);
  END IF;
END;

CALL pedidos_nota_credito_aplicada();

DROP PROCEDURE pedidos_nota_credito_aplicada;
