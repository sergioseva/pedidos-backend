-- Saldo inicial de caja: lo que habia en cada cuenta al empezar un dia, para arrancar el control
-- de caja a mitad de mes (sin esperar a un cierre de fin de mes). Ver SaldoCajaService.
-- CREATE TABLE sin IF NOT EXISTS a proposito: si Hibernate ya la hubiera creado, que falle fuerte
-- en vez de dejar el esquema que infirio (ver CLAUDE.md, br_borrador).
CREATE TABLE si_saldo_inicial (
    si_saldo_inicial_k INT NOT NULL AUTO_INCREMENT,
    si_fecha DATE NOT NULL,
    si_efectivo DOUBLE NOT NULL,
    si_banco DOUBLE NOT NULL,
    si_mercadopago DOUBLE NOT NULL,
    si_observaciones VARCHAR(500),
    si_fecha_registro DATETIME,
    PRIMARY KEY (si_saldo_inicial_k),
    UNIQUE KEY uk_si_fecha (si_fecha)
);
