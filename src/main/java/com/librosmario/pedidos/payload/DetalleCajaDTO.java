package com.librosmario.pedidos.payload;

import java.util.Date;

/**
 * Una linea del detalle de Caja: que movimiento concreto -- venta de mostrador, cobro de
 * consignacion, socio, movimiento manual, factura o gasto -- aporto a los totales del resumen.
 */
public class DetalleCajaDTO {

	public static final String ORIGEN_VENTA = "VENTA";
	public static final String ORIGEN_CONSIGNACION = "CONSIGNACION";
	public static final String ORIGEN_SOCIO = "SOCIO";
	public static final String ORIGEN_MANUAL = "MANUAL";
	public static final String ORIGEN_FACTURA = "FACTURA";
	public static final String ORIGEN_GASTO = "GASTO";
	public static final String ORIGEN_SENIA = "SENIA";

	private final String origen;
	private final Date fecha;
	private final String medioPago;
	private final String descripcion;
	private final double monto;
	/**
	 * Id del documento de origen (Venta, el remito de venta de una consignacion, MovimientoSocio,
	 * MovimientoCaja, Factura o Gasto), para que la pantalla pueda abrir su detalle completo. Esta fila ya
	 * resume lo esencial; esto es solo la llave para ir a buscar el resto.
	 */
	private final Integer origenId;

	public DetalleCajaDTO(String origen, Date fecha, String medioPago, String descripcion, double monto,
			Integer origenId) {
		this.origen = origen;
		this.fecha = fecha;
		this.medioPago = medioPago;
		this.descripcion = descripcion;
		this.monto = monto;
		this.origenId = origenId;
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

	public Integer getOrigenId() {
		return origenId;
	}
}
