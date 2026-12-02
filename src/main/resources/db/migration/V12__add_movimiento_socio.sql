-- Cuenta corriente de socios: retiros, aportes, pagos por cuenta de otro socio y compensaciones.
-- Reemplaza "PAGAR GABRIEL / MIS ADELANTOS". El monto se guarda ya con el signo puesto (negativo
-- en un retiro) y nunca se reescribe: no hay UPDATE sobre esta tabla, solo alta y baja.

CREATE TABLE IF NOT EXISTS ms_movimiento_socio (
  ms_movimiento_socio_k INT NOT NULL AUTO_INCREMENT,
  ms_fecha DATETIME,
  ms_socio VARCHAR(20),
  ms_tipo VARCHAR(20),
  ms_monto DOUBLE,
  ms_detalle VARCHAR(255),
  ms_contraparte VARCHAR(20),
  PRIMARY KEY (ms_movimiento_socio_k)
);

-- Si el CREATE de arriba encontro la tabla ya hecha por ddl-auto, estos MODIFY la dejan con los
-- tipos correctos de todas formas (ver la lesson de br_borrador en V9).
ALTER TABLE ms_movimiento_socio MODIFY COLUMN ms_socio VARCHAR(20);
ALTER TABLE ms_movimiento_socio MODIFY COLUMN ms_tipo VARCHAR(20);
ALTER TABLE ms_movimiento_socio MODIFY COLUMN ms_contraparte VARCHAR(20);
