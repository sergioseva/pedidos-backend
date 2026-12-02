package com.librosmario.pedidos.entity;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * El medio de pago de una venta o de un movimiento manual de caja. Compartido entre {@link Venta}
 * y {@link MovimientoCaja} -- ninguno de los dos es el dueño del concepto, asi que vive aparte.
 *
 * Un {@link LinkedHashSet} y no un enum: el desplegable y el resumen de caja necesitan mostrarlos
 * en un orden fijo (efectivo primero, que es el mas usado), y un Set comun no lo garantiza.
 */
public final class MedioPago {

	public static final String EFECTIVO = "EFECTIVO";
	public static final String TARJETA_CREDITO = "TARJETA_CREDITO";
	public static final String TARJETA_DEBITO = "TARJETA_DEBITO";
	public static final String TRANSFERENCIA_MERCADOPAGO = "TRANSFERENCIA_MERCADOPAGO";
	public static final String TRANSFERENCIA_BBVA = "TRANSFERENCIA_BBVA";

	public static final Set<String> VALORES;

	static {
		Set<String> valores = new LinkedHashSet<>();
		valores.add(EFECTIVO);
		valores.add(TARJETA_CREDITO);
		valores.add(TARJETA_DEBITO);
		valores.add(TRANSFERENCIA_MERCADOPAGO);
		valores.add(TRANSFERENCIA_BBVA);
		VALORES = valores;
	}

	private MedioPago() {
	}
}
