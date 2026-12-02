-- Cierre de caja mensual: lo UNICO que se guarda es lo contado por Natalia en efectivo, Banco
-- Frances, Mercado Pago y dolares. Lo que el sistema calcula que deberia haber nunca se persiste,
-- se recalcula siempre a partir de Venta, Recibo, Gasto y MovimientoSocio.

CREATE TABLE IF NOT EXISTS cc_cierre_caja (
  cc_cierre_caja_k INT NOT NULL AUTO_INCREMENT,
  cc_mes DATETIME,
  cc_efectivo DOUBLE,
  cc_banco DOUBLE,
  cc_mercadopago DOUBLE,
  cc_dolares DOUBLE,
  cc_observaciones VARCHAR(255),
  cc_fecha_registro DATETIME,
  PRIMARY KEY (cc_cierre_caja_k),
  CONSTRAINT uk_cc_mes UNIQUE (cc_mes)
);
