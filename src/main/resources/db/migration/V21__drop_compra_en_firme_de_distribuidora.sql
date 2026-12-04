-- V18 agrego ed_compra_en_firme asumiendo que una distribuidora o bien vende primero y factura
-- despues (consignacion) o bien se le compra en firme, nunca las dos cosas. Eso estaba mal: la
-- misma distribuidora puede vender en cualquiera de las dos modalidades segun la factura (ver
-- Factura.tipo), asi que la columna no tiene uso real -- se sacaba del desplegable de distribuidora
-- al crear una Cuenta de Proveedor, y eso ya no corresponde.
--
-- Mismo motivo que V14 para el chequeo de information_schema antes del DROP: MySQL no tiene
-- DROP COLUMN IF EXISTS, y ddl-auto=update puede haber borrado la columna antes (al sacarla de la
-- entidad) o esta migracion puede correr sobre una base que nunca llego a tener V18.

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

CALL pedidos_drop_column('ed_editorial', 'ed_compra_en_firme');

DROP PROCEDURE pedidos_drop_column;
