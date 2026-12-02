-- Un retiro o un aporte de un socio mueve plata real de la caja, asi que tambien necesita medio
-- de pago para poder sumarse al resumen de Caja por medio, igual que las ventas y los cobros de
-- consignacion. Compensacion y pago por cuenta de otro socio no tocan la caja y quedan en null.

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

CALL pedidos_add_column('ms_movimiento_socio', 'ms_medio_pago', 'VARCHAR(40)');

DROP PROCEDURE pedidos_add_column;
