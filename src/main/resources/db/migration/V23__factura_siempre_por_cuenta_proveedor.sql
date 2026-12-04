-- V17 le dio a una factura de COMPRA un destinatario propio (fa_distribuidora_ed), distinto del
-- de una de CONSIGNACION (fa_cuenta_proveedor_cp). Eso estaba mal: el mismo proveedor (Librum,
-- SBS, etc.) puede tener mas de una cuenta segun el titular que factura (Librum-Sergio,
-- Librum-Natalia), y esa distincion tiene que estar disponible para las dos modalidades, no solo
-- para consignacion. De ahora en mas toda factura -- sea COMPRA o CONSIGNACION -- elige una
-- Cuenta de Proveedor; fa_distribuidora_ed deja de usarse.
--
-- No hace falta migrar datos: las unicas filas con fa_distribuidora_ed seteado son de pruebas de
-- esta misma sesion (nunca llego a usarse en serio), asi que el DROP es seguro.
--
-- Mismo motivo que V14/V21 para los chequeos de information_schema antes del DROP: MySQL no tiene
-- DROP COLUMN/FOREIGN KEY IF EXISTS, y ddl-auto=update puede haber borrado la columna antes (al
-- sacarla de la entidad) o esta migracion puede correr sobre una base que nunca llego a tener V17.

DROP PROCEDURE IF EXISTS pedidos_drop_foreign_key;

CREATE PROCEDURE pedidos_drop_foreign_key(IN tabla VARCHAR(64), IN restriccion VARCHAR(64))
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
             WHERE TABLE_SCHEMA = DATABASE()
               AND TABLE_NAME = tabla
               AND CONSTRAINT_NAME = restriccion) THEN
    SET @ddl = CONCAT('ALTER TABLE `', tabla, '` DROP FOREIGN KEY `', restriccion, '`');
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END;

CALL pedidos_drop_foreign_key('fa_factura', 'fk_fa_distribuidora');

DROP PROCEDURE pedidos_drop_foreign_key;

DROP PROCEDURE IF EXISTS pedidos_drop_column;

CREATE PROCEDURE pedidos_drop_column(IN tabla VARCHAR(64), IN columna VARCHAR(64))
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.COLUMNS
             WHERE TABLE_SCHEMA = DATABASE()
               AND TABLE_NAME = tabla
               AND COLUMN_NAME = columna) THEN
    SET @ddl = CONCAT('ALTER TABLE `', tabla, '` DROP COLUMN `', columna, '`');
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END;

CALL pedidos_drop_column('fa_factura', 'fa_distribuidora_ed');

DROP PROCEDURE pedidos_drop_column;
