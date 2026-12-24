package com.librosmario.pedidos.payload;

/**
 * Una cuenta de proveedor con lo que tiene hoy pendiente de facturar, para el desplegable y para
 * la pantalla de "ventas pendientes de facturar".
 *
 * El monto se calcula en el momento y no se cachea: la consulta tarda un par de milisegundos y
 * una cache habria que invalidarla en cada venta y cada asignacion de factura.
 */
public class ResumenCuentaProveedorDTO {

	private final Integer id;
	private final String distribuidora;
	private final String titular;
	private final Double margen;
	private final double totalPendiente;
	private final double montoPendiente;
	private final double facturasSinPagar;

	public ResumenCuentaProveedorDTO(Integer id, String distribuidora, String titular, Double margen,
			Double totalPendiente, Double montoPendiente, Double facturasSinPagar) {
		this.id = id;
		this.distribuidora = distribuidora;
		this.titular = titular;
		this.margen = margen;
		this.totalPendiente = totalPendiente == null ? 0d : totalPendiente;
		this.montoPendiente = montoPendiente == null ? 0d : montoPendiente;
		this.facturasSinPagar = facturasSinPagar == null ? 0d : redondear(facturasSinPagar);
	}

	public Integer getId() {
		return id;
	}

	public String getDistribuidora() {
		return distribuidora;
	}

	public String getTitular() {
		return titular;
	}

	public Double getMargen() {
		return margen;
	}

	/** Lo vendido sin descontar el margen: el total de tapa de lo todavia pendiente de facturar. */
	public double getTotalPendiente() {
		return totalPendiente;
	}

	/** Lo que se le va a facturar: el total de tapa menos el margen que se queda la libreria. */
	public double getMontoPendiente() {
		return montoPendiente;
	}

	/**
	 * Las facturas pendientes de pago menos sus notas de credito y las que no se aplicaron a
	 * ninguna: lo mismo que "Deuda total" de Facturas. Negativo si las notas superan lo pendiente.
	 */
	public double getFacturasSinPagar() {
		return facturasSinPagar;
	}

	/** Todo lo que se le debe: lo ya facturado sin pagar mas lo vendido que falta facturar. */
	public double getDeudaTotal() {
		return redondear(facturasSinPagar + montoPendiente);
	}

	private static double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}
}
