-- Gastos reales del negocio (sueldos, alquiler, impuestos, servicios, insumos, fletes). Nunca un
-- retiro personal de un socio -- eso se modela aparte en la fase 3 (MovimientoSocio) -- ni el
-- costo de mercaderia comprada en firme, que ya vive en pe_pedido/pi_pedido_item.

CREATE TABLE IF NOT EXISTS ga_gasto (
  ga_gasto_k INT NOT NULL AUTO_INCREMENT,
  ga_fecha DATETIME,
  ga_categoria VARCHAR(20),
  ga_monto DOUBLE,
  ga_detalle VARCHAR(255),
  ga_recurrente TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (ga_gasto_k)
);

-- Si el CREATE de arriba encontro la tabla ya hecha por ddl-auto, este MODIFY la deja con el tipo
-- correcto de todas formas (ver la lesson de br_borrador en V9).
ALTER TABLE ga_gasto MODIFY COLUMN ga_categoria VARCHAR(20);
