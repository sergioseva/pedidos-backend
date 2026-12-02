package com.librosmario.pedidos.payload;

/**
 * Lo que entro por un medio de pago en el periodo: ventas de mostrador, cobros de comercios en
 * consignacion, retiros y aportes de socios, y movimientos manuales.
 */
public class ResumenCajaDTO {

	private final String medioPago;
	private final double ventas;
	private final double consignacion;
	private final double socios;
	private final double manual;
	private final double total;

	public ResumenCajaDTO(String medioPago, double ventas, double consignacion, double socios, double manual,
			double total) {
		this.medioPago = medioPago;
		this.ventas = ventas;
		this.consignacion = consignacion;
		this.socios = socios;
		this.manual = manual;
		this.total = total;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public double getVentas() {
		return ventas;
	}

	public double getConsignacion() {
		return consignacion;
	}

	public double getSocios() {
		return socios;
	}

	public double getManual() {
		return manual;
	}

	public double getTotal() {
		return total;
	}
}
