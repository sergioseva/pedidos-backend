-- Nuevo rol para dar acceso al menu de Contabilidad (Caja, Gastos, Socios, Facturas, Cierre de
-- Caja, Resultado del Mes) sin volver admin a quien lo tenga -- pensado para un contador externo
-- que no debe poder, por ejemplo, gestionar usuarios ni el resto de Configuracion.
--
-- roles.id es auto-incremental (a diferencia de los dos primeros roles, cargados a mano con id
-- fijo antes de que existiera Flyway, ver script_db.sql): se inserta por nombre, nunca por id
-- fijo, y el WHERE NOT EXISTS lo hace seguro de re-ejecutar.
INSERT INTO roles (name)
SELECT 'ROLE_CONTABLE' WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ROLE_CONTABLE');
