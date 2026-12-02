-- El modelo de V10 (una distribuidora nos consigna stock a NOSOTROS, con remitos de
-- recepcion/devolucion/venta) resulto estar mal entendido: no se maneja ningun stock de
-- proveedor. La distribuidora manda los libros sin que el sistema lo registre; se vende primero
-- (ve_venta/vi_venta_item, etiqueteado con la cuenta de proveedor del libro) y recien cuando
-- llega la factura real hay una deuda con fecha de pago. Esta migracion saca la maquinaria de
-- remitos de proveedor y agrega lo nuevo: fa_factura y los campos de vi_venta_item.
--
-- cp_cuenta_proveedor (V10) se mantiene: sigue sirviendo como el default de margen por
-- distribuidora + titular, solo que ya no es destinatario de un Remito.
--
-- Igual que V10, los ALTER van detras de chequeos a information_schema: MySQL no tiene
-- DROP COLUMN/FOREIGN KEY IF EXISTS en la version 5.7 que usa el entorno local, y ddl-auto=update
-- puede haber creado o borrado estas columnas antes de que esta migracion corra.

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

CALL pedidos_drop_foreign_key('re_remito', 'fk_re_cuenta_proveedor');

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

-- re_cuenta_proveedor_cp ya no es destinatario de nada: ese rol ahora lo cumple
-- vi_venta_item.vi_cuenta_proveedor_cp, uno por linea vendida.
CALL pedidos_drop_column('re_remito', 're_cuenta_proveedor_cp');
CALL pedidos_drop_column('re_remito', 're_margen');

DROP PROCEDURE pedidos_drop_column;

CREATE TABLE IF NOT EXISTS fa_factura (
  fa_factura_k INT NOT NULL AUTO_INCREMENT,
  fa_cuenta_proveedor_cp INT,
  fa_numero VARCHAR(255),
  fa_fecha DATE,
  fa_vencimiento DATE,
  fa_monto DOUBLE,
  fa_pagada TINYINT(1) NOT NULL DEFAULT 0,
  fa_fecha_pago DATE,
  PRIMARY KEY (fa_factura_k),
  CONSTRAINT fk_fa_cuenta_proveedor FOREIGN KEY (fa_cuenta_proveedor_cp)
    REFERENCES cp_cuenta_proveedor(cp_cuenta_proveedor_k)
);

-- Si el CREATE de arriba encontro la tabla ya hecha por ddl-auto, este MODIFY la deja con los
-- tipos correctos de todas formas (misma logica que V9/V10).
ALTER TABLE fa_factura MODIFY COLUMN fa_numero VARCHAR(255);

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

-- Null para un libro de stock propio. Seteado para uno que vende una distribuidora que factura
-- despues -- igual que re_cuenta_proveedor_cp era el destinatario antes, solo que ahora es por
-- linea de venta y no por remito.
CALL pedidos_add_column('vi_venta_item', 'vi_cuenta_proveedor_cp', 'INT');

-- Default de cp_cuenta_proveedor.cp_margen al vender, editable hasta que se asigna una factura.
CALL pedidos_add_column('vi_venta_item', 'vi_margen', 'DOUBLE');

-- Null mientras el item esta pendiente de facturar.
CALL pedidos_add_column('vi_venta_item', 'vi_factura_fa', 'INT');

DROP PROCEDURE pedidos_add_column;

DROP PROCEDURE IF EXISTS pedidos_add_foreign_key;

CREATE PROCEDURE pedidos_add_foreign_key(IN tabla VARCHAR(64), IN restriccion VARCHAR(64), IN definicion VARCHAR(255))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.TABLE_CONSTRAINTS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = tabla
                   AND CONSTRAINT_NAME = restriccion) THEN
    SET @ddl = CONCAT('ALTER TABLE `', tabla, '` ADD CONSTRAINT `', restriccion, '` ', definicion);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END;

CALL pedidos_add_foreign_key('vi_venta_item', 'fk_vi_cuenta_proveedor',
  'FOREIGN KEY (vi_cuenta_proveedor_cp) REFERENCES cp_cuenta_proveedor(cp_cuenta_proveedor_k)');

CALL pedidos_add_foreign_key('vi_venta_item', 'fk_vi_factura',
  'FOREIGN KEY (vi_factura_fa) REFERENCES fa_factura(fa_factura_k)');

DROP PROCEDURE pedidos_add_foreign_key;
