-- Pago dividido de una venta: una parte por un segundo medio (ve_segundo_medio_pago, por
-- ve_monto_segundo_medio) y el resto por el principal (ve_medio_pago). Caja suma cada parte en
-- su medio (VentaRepository.totalPorMedioPago). Las ventas existentes quedan con los dos null:
-- se pagaron por un solo medio.
--
-- Mismo chequeo de information_schema que V31: ddl-auto=update puede haber creado las columnas
-- antes de que esta migracion corra.

DROP PROCEDURE IF EXISTS pedidos_venta_pago_dividido;

CREATE PROCEDURE pedidos_venta_pago_dividido()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 've_venta'
                   AND COLUMN_NAME = 've_segundo_medio_pago') THEN
    ALTER TABLE ve_venta ADD COLUMN ve_segundo_medio_pago VARCHAR(40) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 've_venta'
                   AND COLUMN_NAME = 've_monto_segundo_medio') THEN
    ALTER TABLE ve_venta ADD COLUMN ve_monto_segundo_medio DOUBLE NULL;
  END IF;
END;

CALL pedidos_venta_pago_dividido();

DROP PROCEDURE pedidos_venta_pago_dividido;
