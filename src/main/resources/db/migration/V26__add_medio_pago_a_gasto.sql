-- De donde salio la plata de cada gasto (efectivo, Mercado Pago, BBVA...), para que descuente de
-- esa cuenta en el resumen de Caja. Hasta aca el gasto no lo guardaba y no restaba de ninguna.
--
-- ga_factura_fa marca los gastos que genera el pago de una factura de COMPRA: ese pago ya sale de
-- Caja por la columna de facturas pagadas, asi que Caja los deja afuera para no restarlo dos veces.
--
-- Mismo chequeo de information_schema que V6/V25: en desarrollo ddl-auto puede haber creado las
-- columnas antes de que corra esta migracion.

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

CALL pedidos_add_column('ga_gasto', 'ga_medio_pago', 'VARCHAR(40) NULL');
CALL pedidos_add_column('ga_gasto', 'ga_factura_fa', 'INT NULL');

DROP PROCEDURE pedidos_add_column;

-- Los gastos de factura ya existentes: FacturaService.marcarPagada los creo con categoria
-- MERCADERIA, fecha = fecha de pago, monto = monto de la factura y detalle "Factura <numero> - ...".
-- Sin esta marca, editar uno de esos le pediria un medio de pago y Caja lo restaria dos veces.
-- Los gastos viejos cargados a mano quedan sin medio a proposito: inventarle uno pondria plata en
-- una cuenta que quizas no fue; Caja los lista como "sin medio" para que se corrijan a mano.
UPDATE ga_gasto g
  JOIN fa_factura f
    ON f.fa_tipo = 'COMPRA'
   AND f.fa_pagada = 1
   AND g.ga_categoria = 'MERCADERIA'
   AND g.ga_monto = f.fa_monto
   AND DATE(g.ga_fecha) = DATE(f.fa_fecha_pago)
   AND g.ga_detalle LIKE CONCAT('Factura ', f.fa_numero, ' - %')
   SET g.ga_factura_fa = f.fa_factura_k
 WHERE g.ga_factura_fa IS NULL;
