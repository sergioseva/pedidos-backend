package com.librosmario.pedidos.config;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Date;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.deser.std.DateDeserializers;

/**
 * Un 'yyyy-MM-dd' como medianoche de la zona del servidor, no como medianoche UTC (lo que hace
 * Jackson por defecto con un Date): este servidor corre en America/Argentina/Buenos_Aires, y
 * "2026-12-09" habria quedado guardado como el 8 a las 21 hs -- un gasto cargado hoy no aparecia
 * en Caja de hoy, y uno del 1ro caia en el mes anterior. Es el mismo problema que
 * MovimientoCajaRequestDTO resuelve recibiendo la fecha como String; aca la entidad se recibe
 * directo, asi que se arregla en la deserializacion. Cualquier otro formato (un timestamp
 * completo) sigue por el camino normal de Jackson.
 */
public class FechaLocalDeserializer extends StdDeserializer<Date> {

	private static final long serialVersionUID = 1L;

	public FechaLocalDeserializer() {
		super(Date.class);
	}

	@Override
	public Date deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
		String texto = p.getValueAsString();
		if (texto != null && texto.trim().length() == 10) {
			try {
				return java.sql.Date.valueOf(LocalDate.parse(texto.trim()));
			} catch (DateTimeParseException e) {
				// sigue abajo: que Jackson decida si es valido o no
			}
		}
		return DateDeserializers.DateDeserializer.instance.deserialize(p, ctxt);
	}
}
