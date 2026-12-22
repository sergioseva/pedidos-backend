-- Una venta se puede pagar con todos los medios que haga falta, no solo dos (V32). Cada medio
-- adicional es una fila de vp_venta_pago con su parte; el principal (ve_medio_pago) se sigue
-- quedando con el resto de lo cobrado.
-- CREATE TABLE sin IF NOT EXISTS a proposito, igual que V29: si Hibernate ya la hubiera creado,
-- que falle fuerte en vez de dejar el esquema que infirio.
CREATE TABLE vp_venta_pago (
    vp_venta_pago_k INT NOT NULL AUTO_INCREMENT,
    vp_venta_ve INT NOT NULL,
    vp_medio_pago VARCHAR(40) NOT NULL,
    vp_monto DOUBLE NOT NULL,
    PRIMARY KEY (vp_venta_pago_k),
    UNIQUE KEY uk_vp_venta_medio (vp_venta_ve, vp_medio_pago),
    CONSTRAINT fk_vp_venta FOREIGN KEY (vp_venta_ve) REFERENCES ve_venta (ve_venta_k)
);

-- Los pagos divididos ya cargados pasan a la tabla nueva. Las dos columnas de V32 quedan en la base
-- sin uso (la aplicacion ya no las lee), para no perder el dato si hay que volver a la version anterior.
INSERT INTO vp_venta_pago (vp_venta_ve, vp_medio_pago, vp_monto)
SELECT ve_venta_k, ve_segundo_medio_pago, ve_monto_segundo_medio
FROM ve_venta
WHERE ve_segundo_medio_pago IS NOT NULL AND ve_monto_segundo_medio IS NOT NULL;
