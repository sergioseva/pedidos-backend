-- Un libro que la libreria tiene en consignacion de un distribuidor puede a su vez consignarlo a
-- un comercio; cuando el comercio lo vende (remito de tipo VENTA_CONSIGNACION), esa venta tiene
-- que poder facturarse al distribuidor igual que una venta de mostrador -- mismo circuito que
-- VentaItem.cuentaProveedor/margen/factura, ahora tambien en RemitoItem.
--
-- Mismo motivo que V6 para el chequeo de information_schema antes de cada ALTER: MySQL no tiene
-- ADD COLUMN/CONSTRAINT IF NOT EXISTS, y en desarrollo ddl-auto=update puede haber creado estas
-- columnas en cuanto la entidad existio, antes de que esta migracion corriera.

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

CALL pedidos_add_column('ri_remito_item', 'ri_cuenta_proveedor_cp', 'INT NULL');
CALL pedidos_add_column('ri_remito_item', 'ri_margen', 'DOUBLE NULL');
CALL pedidos_add_column('ri_remito_item', 'ri_factura_fa', 'INT NULL');

DROP PROCEDURE pedidos_add_column;

DROP PROCEDURE IF EXISTS pedidos_add_foreign_key;

CREATE PROCEDURE pedidos_add_foreign_key(IN tabla VARCHAR(64), IN restriccion VARCHAR(64), IN columna VARCHAR(64), IN refTabla VARCHAR(64), IN refColumna VARCHAR(64))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = tabla
                   AND CONSTRAINT_NAME = restriccion) THEN
    SET @ddl = CONCAT('ALTER TABLE `', tabla, '` ADD CONSTRAINT `', restriccion,
                       '` FOREIGN KEY (`', columna, '`) REFERENCES `', refTabla, '` (`', refColumna, '`)');
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END;

CALL pedidos_add_foreign_key('ri_remito_item', 'fk_ri_cuenta_proveedor', 'ri_cuenta_proveedor_cp', 'cp_cuenta_proveedor', 'cp_cuenta_proveedor_k');
CALL pedidos_add_foreign_key('ri_remito_item', 'fk_ri_factura', 'ri_factura_fa', 'fa_factura', 'fa_factura_k');

DROP PROCEDURE pedidos_add_foreign_key;
