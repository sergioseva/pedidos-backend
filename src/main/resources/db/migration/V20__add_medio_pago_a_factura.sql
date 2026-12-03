-- Medio de pago con el que se pago una factura (de cualquiera de los dos tipos), elegido recien
-- al pagarla: hasta entonces es solo una deuda. Alimenta la columna "Facturas" del resumen de
-- Caja por medio de pago (ver CajaService.resumen), igual que un retiro de socio o un movimiento
-- manual. Nullable: las facturas ya pagadas antes de esta version no tienen forma de saber por
-- que medio se pagaron, y quedan afuera de esa columna sin que rompa nada (el resto del calculo
-- las sigue contando igual que antes).
--
-- Mismo motivo que V10/V14/V17/V18/V19 para el chequeo de information_schema: MySQL no tiene
-- ADD COLUMN IF NOT EXISTS, y ddl-auto=update puede haber creado la columna antes de que esta
-- migracion corra.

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

CALL pedidos_add_column('fa_factura', 'fa_medio_pago', 'VARCHAR(40)');

DROP PROCEDURE pedidos_add_column;
