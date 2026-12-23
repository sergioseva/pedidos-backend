package com.librosmario.pedidos.payload;

import java.util.List;

/**
 * Cuanta plata tiene que haber al terminar un mes y donde esta, y cuanto queda descontando lo que
 * se debe. A diferencia de ResultadoMensualDTO no es lo que paso en el mes sino una foto: incluye
 * la caja inicial. Ver PosicionService.
 */
public class PosicionDTO {

	/** Efectivo, banco y Mercado Pago; saldoInicial y saldoFinal null si no hay punto de partida. */
	private final List<SaldoCuentaDTO> cuentas;
	/** yyyy-MM-dd desde cuando cuentan los movimientos. */
	private final String desde;
	private final boolean conPuntoDePartida;
	/** Con el signo de la cuenta corriente: negativo es plata que el socio tiene del negocio. */
	private final List<SaldoSocioDTO> socios;
	/** Los del ultimo cierre de caja, o null. En dolares: no entran en ningun total. */
	private final Double dolares;
	private final String dolaresMes;
	/** Las tres cuentas mas lo que tienen los socios, o null sin punto de partida. */
	private final Double cajaTotal;
	/** Facturas ya recibidas que falta pagar. */
	private final double facturasPendientes;
	/** Libros de proveedores ya vendidos que todavia no facturaron: se debe igual que una factura. */
	private final double sinFacturar;
	/** cajaTotal - facturasPendientes - sinFacturar, o null sin punto de partida. */
	private final Double gananciaTotal;

	public PosicionDTO(List<SaldoCuentaDTO> cuentas, String desde, boolean conPuntoDePartida,
			List<SaldoSocioDTO> socios, Double dolares, String dolaresMes, Double cajaTotal,
			double facturasPendientes, double sinFacturar, Double gananciaTotal) {
		this.cuentas = cuentas;
		this.desde = desde;
		this.conPuntoDePartida = conPuntoDePartida;
		this.socios = socios;
		this.dolares = dolares;
		this.dolaresMes = dolaresMes;
		this.cajaTotal = cajaTotal;
		this.facturasPendientes = facturasPendientes;
		this.sinFacturar = sinFacturar;
		this.gananciaTotal = gananciaTotal;
	}

	public List<SaldoCuentaDTO> getCuentas() {
		return cuentas;
	}

	public String getDesde() {
		return desde;
	}

	public boolean isConPuntoDePartida() {
		return conPuntoDePartida;
	}

	public List<SaldoSocioDTO> getSocios() {
		return socios;
	}

	public Double getDolares() {
		return dolares;
	}

	public String getDolaresMes() {
		return dolaresMes;
	}

	public Double getCajaTotal() {
		return cajaTotal;
	}

	public double getFacturasPendientes() {
		return facturasPendientes;
	}

	public double getSinFacturar() {
		return sinFacturar;
	}

	public Double getGananciaTotal() {
		return gananciaTotal;
	}
}
