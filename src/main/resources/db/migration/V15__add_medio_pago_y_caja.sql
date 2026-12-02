-- Medio de pago de una venta (efectivo, tarjeta de credito/debito, transferencia) y una tabla
-- nueva para los movimientos de caja cargados a mano: reemplazan la hoja de "caja" del Excel.
--
-- Los mismos chequeos a information_schema que V6/V9/V10/V14: MySQL no tiene
-- ADD COLUMN/CREATE TABLE IF NOT EXISTS realmente idempotente frente a ddl-auto=update.

DROP PROCEDURE IF EXISTS pedidos_add_column;

CREATE PROCEDURE pedidos_add_column(IN tabla VARCHAR(64), IN columna VARCHAR(64), IN definicion VARCHAR(255))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = tabla
                   AND COLUMN_NAME = columna) THEN
    SET @ddl = CONCAT('ALTER TABLE `', tabla, '` ADD COLUMN `', columna, '` ', definicion);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END;

CALL pedidos_add_column('ve_venta', 've_medio_pago', 'VARCHAR(40)');

DROP PROCEDURE pedidos_add_column;

CREATE TABLE IF NOT EXISTS mc_movimiento_caja (
  mc_movimiento_caja_k INT NOT NULL AUTO_INCREMENT,
  mc_fecha DATE,
  mc_medio_pago VARCHAR(40),
  mc_tipo VARCHAR(20),
  mc_monto DOUBLE,
  mc_detalle VARCHAR(255),
  PRIMARY KEY (mc_movimiento_caja_k)
);

-- Si el CREATE de arriba encontro la tabla ya hecha por ddl-auto, este MODIFY la deja con los
-- tipos correctos de todas formas (misma logica que V9/V10/V14).
ALTER TABLE mc_movimiento_caja MODIFY COLUMN mc_medio_pago VARCHAR(40);
ALTER TABLE mc_movimiento_caja MODIFY COLUMN mc_tipo VARCHAR(20);
ALTER TABLE mc_movimiento_caja MODIFY COLUMN mc_detalle VARCHAR(255);
