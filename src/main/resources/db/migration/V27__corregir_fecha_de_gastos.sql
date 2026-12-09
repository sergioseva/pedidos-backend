-- Corrige la fecha de los gastos cargados desde la pantalla antes de FechaLocalDeserializer.
--
-- Jackson leia el 'yyyy-MM-dd' de la pantalla como medianoche UTC, y el servidor corre en
-- America/Argentina/Buenos_Aires (UTC-3): un gasto del 15 quedo guardado como el 14 a las 21 hs
-- hora local. Por eso uno del 1ro aparecia en el mes anterior, en Gastos y en el cierre de caja.
--
-- Esos gastos quedaron exactamente 3 horas antes que una medianoche local bien guardada. Que
-- hora del dia tiene una medianoche bien guardada depende de la zona de la conexion JDBC
-- (03:00 con serverTimezone=UTC, 00:00 si fuera hora local), asi que no se supone: se toma de
-- filas que el sistema siempre guardo bien, como medianoche local --
--   * ms_movimiento_socio.ms_fecha (DATETIME, MovimientoSocioService.parseFecha), y
--   * los gastos que genera el pago de una factura (ga_factura_fa, FacturaService.parseFecha).
-- Se usa la hora mas frecuente entre ellas. Si no hay ninguna fila de referencia, @correcta
-- queda NULL y el UPDATE no toca nada: mejor no corregir que corregir a ciegas.
--
-- Solo se corren los gastos a mano (ga_factura_fa IS NULL) cuya hora es exactamente la de
-- referencia menos 3 horas: la pantalla solo manda dias, asi que ningun gasto bien cargado tiene
-- esa hora. Corrida dos veces no hace nada la segunda: los corregidos ya tienen la hora buena.
-- Argentina no tiene horario de verano desde 2009, asi que el desfase es siempre de 3 horas.

SET @correcta = (
  SELECT r.hora FROM (
    SELECT TIME(ms_fecha) AS hora FROM ms_movimiento_socio WHERE ms_fecha IS NOT NULL
    UNION ALL
    SELECT TIME(ga_fecha) AS hora FROM ga_gasto WHERE ga_factura_fa IS NOT NULL AND ga_fecha IS NOT NULL
  ) r
  GROUP BY r.hora
  ORDER BY COUNT(*) DESC
  LIMIT 1
);

UPDATE ga_gasto
   SET ga_fecha = ga_fecha + INTERVAL 3 HOUR
 WHERE ga_factura_fa IS NULL
   AND ga_fecha IS NOT NULL
   AND @correcta IS NOT NULL
   AND TIME(ga_fecha) <> CAST(@correcta AS TIME)
   AND TIME(ga_fecha + INTERVAL 3 HOUR) = CAST(@correcta AS TIME);
