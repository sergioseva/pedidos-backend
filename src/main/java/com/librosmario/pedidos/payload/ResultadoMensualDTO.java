package com.librosmario.pedidos.payload;

/**
 * El resultado (ganancia) de un mes: nunca se guarda, se calcula siempre a partir de Venta,
 * Remito y Gasto. Los retiros y aportes de socios no entran aca -- son movimiento de patrimonio
 * entre el negocio y sus dueños, no resultado del negocio.
 */
public class ResultadoMensualDTO {

	private final String mes;
	private final double ventasMostrador;
	private final double ingresoComercioConsignacion;
	private final double margenProveedorConsignacion;
	private final double gastos;
	private final double resultadoNeto;
	private final PosicionDTO posicion;

	public ResultadoMensualDTO(String mes, double ventasMostrador, double ingresoComercioConsignacion,
			double margenProveedorConsignacion, double gastos, PosicionDTO posicion) {
		this.mes = mes;
		this.ventasMostrador = ventasMostrador;
		this.ingresoComercioConsignacion = ingresoComercioConsignacion;
		this.margenProveedorConsignacion = margenProveedorConsignacion;
		this.gastos = gastos;
		this.posicion = posicion;
		this.resultadoNeto = ventasMostrador + ingresoComercioConsignacion + margenProveedorConsignacion - gastos;
	}

	public String getMes() {
		return mes;
	}

	public double getVentasMostrador() {
		return ventasMostrador;
	}

	public double getIngresoComercioConsignacion() {
		return ingresoComercioConsignacion;
	}

	public double getMargenProveedorConsignacion() {
		return margenProveedorConsignacion;
	}

	public double getGastos() {
		return gastos;
	}

	/** Caja total y ganancia total al terminar el mes: una foto, no lo que paso en el mes. */
	public PosicionDTO getPosicion() {
		return posicion;
	}

	public double getResultadoNeto() {
		return resultadoNeto;
	}
}
