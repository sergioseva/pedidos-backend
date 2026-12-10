-- Seña de pedido como movimiento de Caja.
--
-- pe_medio_pago: por donde entro la seña (efectivo, Mercado Pago, BBVA...). Caja suma pe_senia por
-- ese medio. Los pedidos anteriores quedan sin medio a proposito: inventarles uno meteria en una
-- cuenta plata que quizas nunca paso por ahi, y Caja nunca los habia contado.
--
-- ve_pedido_pe / ve_senia: la venta con la que el cliente retira lo que habia señado. ve_total
-- sigue siendo el ticket completo (lo vendido); ve_senia es la parte que ya se habia cobrado con el
-- pedido, y Caja la descuenta de la venta para no contar esa plata dos veces. Se copia al vender,
-- igual que re_comision: editar el pedido despues no puede cambiar lo que dice una venta cerrada.
--
-- Mismo chequeo de information_schema que V6/V26: en desarrollo ddl-auto puede haber creado las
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

CALL pedidos_add_column('pe_pedido', 'pe_medio_pago', 'VARCHAR(40) NULL');
CALL pedidos_add_column('ve_venta', 've_pedido_pe', 'INT NULL');
CALL pedidos_add_column('ve_venta', 've_senia', 'DOUBLE NULL');

DROP PROCEDURE pedidos_add_column;

-- Un pedido se retira una sola vez: sin esta clave, dos ventas cargadas a la vez podrian descontar
-- la misma seña dos veces. VentaService ya lo chequea; esto lo cierra en la base. MySQL deja varios
-- NULL en una UNIQUE, asi que las ventas sin pedido no chocan entre si.
ALTER TABLE ve_venta ADD UNIQUE KEY uk_ve_pedido (ve_pedido_pe);
