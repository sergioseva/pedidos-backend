-- Pagos parciales de consignacion: un remito de venta pasa a tener cero o mas recibos, porque el
-- comercio deposita lo que puede y no siempre el total. Hasta aca una restriccion unica sobre
-- rc_remito_re garantizaba un solo recibo por remito; hay que sacarla.
--
-- No se la puede borrar por nombre: V6 la llama uk_rc_remito, pero si Hibernate creo la tabla
-- antes que la migracion (ddl-auto=update, ver CLAUDE.md) se llama UK<hash>, y en desarrollo es
-- asi. Se borra cualquier indice unico que tenga solo rc_remito_re.
--
-- Antes se crea un indice comun sobre la columna: la clave foranea fk_rc_remito necesita uno, y
-- MySQL se niega a borrar el unico que tiene (error 1553).

DROP PROCEDURE IF EXISTS pedidos_pagos_parciales;

CREATE PROCEDURE pedidos_pagos_parciales()
BEGIN
  DECLARE fin INT DEFAULT 0;
  DECLARE indice VARCHAR(64);
  DECLARE unicos CURSOR FOR
    SELECT s.INDEX_NAME FROM information_schema.STATISTICS s
     WHERE s.TABLE_SCHEMA = DATABASE()
       AND s.TABLE_NAME = 'rc_recibo'
       AND s.NON_UNIQUE = 0
       AND s.INDEX_NAME <> 'PRIMARY'
     GROUP BY s.INDEX_NAME
    HAVING COUNT(*) = 1 AND MAX(s.COLUMN_NAME) = 'rc_remito_re';
  DECLARE CONTINUE HANDLER FOR NOT FOUND SET fin = 1;

  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND TABLE_NAME = 'rc_recibo'
                   AND INDEX_NAME = 'idx_rc_remito') THEN
    CREATE INDEX idx_rc_remito ON rc_recibo (rc_remito_re);
  END IF;

  OPEN unicos;
  borrar: LOOP
    FETCH unicos INTO indice;
    IF fin = 1 THEN
      LEAVE borrar;
    END IF;
    SET @ddl = CONCAT('ALTER TABLE `rc_recibo` DROP INDEX `', indice, '`');
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END LOOP;
  CLOSE unicos;
END;

CALL pedidos_pagos_parciales();

DROP PROCEDURE pedidos_pagos_parciales;
