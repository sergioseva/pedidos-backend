-- Cuenta de proveedor: una distribuidora que nos consigna stock a NOSOTROS, en la direccion
-- opuesta a la consignacion a comercios (V5/V6). Una distribuidora puede tener mas de una
-- cuenta -- una por titular -- cuando factura con margenes distintos segun a nombre de quien
-- va la factura (p.ej. Catapulta con Sergio y con Natalia).
--
-- Los ALTER sobre re_remito van detras de un chequeo a information_schema por la misma razon
-- que V6/V7: MySQL no tiene ADD COLUMN IF NOT EXISTS, y en desarrollo ddl-auto=update crea la
-- columna en cuanto la entidad existe. Si eso pasa antes de que esta migracion corra, el ALTER a
-- secas falla, Flyway marca la version como fallida y la aplicacion no arranca.

CREATE TABLE IF NOT EXISTS cp_cuenta_proveedor (
  cp_cuenta_proveedor_k INT NOT NULL AUTO_INCREMENT,
  cp_distribuidora_ed INT,
  cp_titular VARCHAR(20),
  cp_margen DOUBLE,
  cp_activa TINYINT(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (cp_cuenta_proveedor_k),
  CONSTRAINT fk_cp_distribuidora FOREIGN KEY (cp_distribuidora_ed) REFERENCES ed_editorial(ed_editorial_k)
);

-- Si el CREATE de arriba encontro la tabla ya hecha por ddl-auto, estos MODIFY la dejan con los
-- tipos correctos de todas formas: un IF NOT EXISTS que no crea nada no es garantia de que la
-- tabla este bien (ver la lesson de br_borrador en V9).
ALTER TABLE cp_cuenta_proveedor MODIFY COLUMN cp_titular VARCHAR(20);
ALTER TABLE cp_cuenta_proveedor MODIFY COLUMN cp_margen DOUBLE;

-- re_tipo nacio pensado para 'DEVOLUCION'/'CONSIGNACION'/'RETIRO'/'VENTA_CONSIGNACION' (18
-- caracteres como mucho) y quedo en VARCHAR(20). Los tipos de proveedor son mas largos
-- ('RECEPCION_CONSIGNACION_PROVEEDOR', 33) para no abreviarlos de forma críptica. MODIFY es
-- idempotente, igual que en V9: correrlo de nuevo sobre una columna que ya es VARCHAR(40) no
-- cambia nada.
ALTER TABLE re_remito MODIFY COLUMN re_tipo VARCHAR(40);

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

-- Destinatario de un remito de proveedor: exactamente uno de re_distribuidora_ed, re_comercio_cm
-- y re_cuenta_proveedor_cp esta seteado, segun re_tipo.
CALL pedidos_add_column('re_remito', 're_cuenta_proveedor_cp', 'INT');

-- Margen de la libreria congelado al liquidar, solo en remitos de venta de proveedor. Mismo
-- motivo que re_comision: renegociar el margen despues no puede reescribir una liquidacion ya
-- emitida.
CALL pedidos_add_column('re_remito', 're_margen', 'DOUBLE');

DROP PROCEDURE pedidos_add_column;

-- Mismo chequeo que pedidos_add_column pero para una constraint: ddl-auto tambien crea la FK del
-- @JoinColumn en cuanto el campo existe en la entidad, asi que un ADD CONSTRAINT a secas tiene la
-- misma carrera.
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

CALL pedidos_add_foreign_key('re_remito', 'fk_re_cuenta_proveedor',
  'FOREIGN KEY (re_cuenta_proveedor_cp) REFERENCES cp_cuenta_proveedor(cp_cuenta_proveedor_k)');

DROP PROCEDURE pedidos_add_foreign_key;
