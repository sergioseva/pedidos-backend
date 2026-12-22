-- Descuento en plata al liquidar una venta de consignacion (re_descuento): se resta del neto
-- (tapa menos comision) y queda congelado en el remito, igual que re_comision. Los remitos
-- existentes quedan en null: sin descuento.
--
-- Mismo chequeo de information_schema que V32: ddl-auto=update puede haber creado la columna
-- antes de que esta migracion corra.

DROP PROCEDURE IF EXISTS pedidos_descuento_liquidacion;

CREATE PROCEDURE pedidos_descuento_liquidacion()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 're_remito'
                   AND COLUMN_NAME = 're_descuento') THEN
    ALTER TABLE re_remito ADD COLUMN re_descuento DOUBLE NULL;
  END IF;
END;

CALL pedidos_descuento_liquidacion();

DROP PROCEDURE pedidos_descuento_liquidacion;
