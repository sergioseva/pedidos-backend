package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;

import com.librosmario.pedidos.exception.BadRequestException;

/** La fecha de lo que se carga a mano y sale en Caja: movimientos de caja y de socios. */
final class FechaMovimiento {

	private FechaMovimiento() {
	}

	/**
	 * La pantalla manda solo el dia. Si es hoy, el movimiento se esta haciendo ahora y lleva esta
	 * hora, para que el detalle lo ordene entre las ventas; de otro dia no se sabe la hora y queda
	 * a las 00:00, en vez de inventarle la de la carga. Null si no vino fecha.
	 */
	static Date alCargar(String fecha) {
		if (fecha == null || fecha.trim().isEmpty()) {
			return null;
		}
		try {
			LocalDate dia = LocalDate.parse(fecha.trim());
			LocalDateTime ahora = LocalDateTime.now();
			return aDate(dia.equals(ahora.toLocalDate()) ? ahora : dia.atStartOfDay());
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: " + fecha);
		}
	}

	/** El limite de arriba de una busqueda: sin esto, lo cargado con hora el ultimo dia queda afuera. */
	static Date finDelDia(Date dia) {
		return aDate(dia.toInstant().atZone(ZoneId.systemDefault()).toLocalDate().atTime(LocalTime.MAX));
	}

	private static Date aDate(LocalDateTime fecha) {
		return Date.from(fecha.atZone(ZoneId.systemDefault()).toInstant());
	}
}
