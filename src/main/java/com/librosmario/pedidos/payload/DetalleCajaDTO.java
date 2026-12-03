package com.librosmario.pedidos.payload;

import java.util.Date;

/**
 * Una linea del detalle de Caja: que movimiento concreto -- venta de mostrador, cobro de
 * consignacion o movimiento manual -- aporto a los totales del resumen.
 */
public class DetalleCajaDTO {

	public static final String ORIGEN_VENTA = "VENTA";
	public static final String ORIGEN_CONSIGNACION = "CONSIGNACION";
	public static final String ORIGEN_SOCIO = "SOCIO";
	public static final String ORIGEN_MANUAL = "MANUAL";
	public static final String ORIGEN_FACTURA = "FACTURA";

	private final String origen;
	private final Date fecha;
	private final String medioPago;
	private final String descripcion;
	private final double monto;

	public DetalleCajaDTO(String origen, Date fecha, String medioPago, String descripcion, double monto) {
		this.origen = origen;
		this.fecha = fecha;
		this.medioPago = medioPago;
		this.descripcion = descripcion;
		this.monto = monto;
	}

	public String getOrigen() {
		return origen;
	}

	public Date getFecha() {
		return fecha;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public String getDescripcion() {
		return descripcion;
	}

	public double getMonto() {
		return monto;
	}
}
