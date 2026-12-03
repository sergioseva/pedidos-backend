-- fa_factura (V14) nacio pensada solo para la cuenta de proveedor que vende primero y factura
-- despues. Esta migracion la extiende para cubrir tambien la factura de compra en firme (una
-- distribuidora que manda mercaderia para quedarse en stock propio): un solo circuito de
-- facturas, distinguido por fa_tipo. fa_cuenta_proveedor_cp sigue siendo el destinatario para
-- CONSIGNACION; fa_distribuidora_ed es el nuevo para COMPRA -- exactamente uno de los dos esta
-- seteado segun fa_tipo, igual que el destinatario de un Remito segun re_tipo.
--
-- fa_factura ya tiene filas reales en produccion (V14 viene de un release anterior), asi que
-- esto es puramente aditivo: se agrega la columna, se completa con el unico valor que tenia
-- sentido para todo lo cargado hasta ahora (CONSIGNACION) y recien despues se la deja NOT NULL.
--
-- Mismo motivo que V10/V14 para los chequeos de information_schema: MySQL no tiene
-- ADD COLUMN IF NOT EXISTS, y ddl-auto=update puede haber creado estas columnas antes de que
-- esta migracion corra.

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

CALL pedidos_add_column('fa_factura', 'fa_tipo', 'VARCHAR(20)');
CALL pedidos_add_column('fa_factura', 'fa_distribuidora_ed', 'INT');

DROP PROCEDURE pedidos_add_column;

-- Todo lo cargado hasta ahora es del circuito original (cuenta de proveedor que vende primero y
-- factura despues); fa_tipo solo existe desde esta version, asi que llega NULL en esas filas.
UPDATE fa_factura SET fa_tipo = 'CONSIGNACION' WHERE fa_tipo IS NULL;

ALTER TABLE fa_factura MODIFY COLUMN fa_tipo VARCHAR(20) NOT NULL;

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

CALL pedidos_add_foreign_key('fa_factura', 'fk_fa_distribuidora',
  'FOREIGN KEY (fa_distribuidora_ed) REFERENCES ed_editorial(ed_editorial_k)');

DROP PROCEDURE pedidos_add_foreign_key;
