-- Descuento en plata sobre una venta de mostrador (ve_descuento). ve_total pasa a ser lo vendido
-- ya descontado (suma de lineas menos el descuento), asi Caja, el cierre y los reportes lo toman
-- sin cambios. Las ventas existentes quedan en null: sin descuento, y su ve_total no cambia.
--
-- Mismo chequeo de information_schema que V33.

DROP PROCEDURE IF EXISTS pedidos_descuento_venta;

CREATE PROCEDURE pedidos_descuento_venta()
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 've_venta'
                   AND COLUMN_NAME = 've_descuento') THEN
    ALTER TABLE ve_venta ADD COLUMN ve_descuento DOUBLE NULL;
  END IF;
END;

CALL pedidos_descuento_venta();

DROP PROCEDURE pedidos_descuento_venta;
