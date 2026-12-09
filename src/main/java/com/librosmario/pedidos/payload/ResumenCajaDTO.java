package com.librosmario.pedidos.payload;

/**
 * Lo que entro (y lo que salio) por un medio de pago en el periodo: ventas de mostrador, cobros
 * de comercios en consignacion, retiros y aportes de socios, movimientos manuales, y facturas
 * pagadas, y gastos. facturas y gastos ya vienen negativos (es plata que salio), igual que manual/socios cuando son
 * un egreso.
 */
public class ResumenCajaDTO {

	private final String medioPago;
	private final double ventas;
	private final double consignacion;
	private final double socios;
	private final double manual;
	private final double facturas;
	private final double gastos;
	private final double total;

	public ResumenCajaDTO(String medioPago, double ventas, double consignacion, double socios, double manual,
			double facturas, double gastos, double total) {
		this.medioPago = medioPago;
		this.ventas = ventas;
		this.consignacion = consignacion;
		this.socios = socios;
		this.manual = manual;
		this.facturas = facturas;
		this.gastos = gastos;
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

	public double getFacturas() {
		return facturas;
	}

	public double getGastos() {
		return gastos;
	}

	public double getTotal() {
		return total;
	}
}
