package com.librosmario.pedidos.payload;

/**
 * Una cuenta (efectivo, banco, Mercado Pago) en un periodo: con cuanto arranco, cuanto se movio y
 * con cuanto deberia terminar. saldoInicial y saldoFinal son null si no hay ningun cierre de caja
 * anterior del que partir. En el cierre de caja trae ademas lo contado y la diferencia.
 */
public class SaldoCuentaDTO {

	private final String cuenta;
	private final Double saldoInicial;
	private final double movimientos;
	private final Double saldoFinal;
	private final Double contado;
	/** Positiva: sobra. Negativa: falta. Null si no hay contado o no hay saldo inicial. */
	private final Double diferencia;

	public SaldoCuentaDTO(String cuenta, Double saldoInicial, double movimientos, Double contado) {
		this.cuenta = cuenta;
		this.saldoInicial = saldoInicial;
		this.movimientos = movimientos;
		this.saldoFinal = saldoInicial == null ? null : redondear(saldoInicial + movimientos);
		this.contado = contado;
		this.diferencia = contado == null || saldoFinal == null ? null : redondear(contado - saldoFinal);
	}

	private static double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}

	public String getCuenta() {
		return cuenta;
	}

	public Double getSaldoInicial() {
		return saldoInicial;
	}

	public double getMovimientos() {
		return movimientos;
	}

	public Double getSaldoFinal() {
		return saldoFinal;
	}

	public Double getContado() {
		return contado;
	}

	public Double getDiferencia() {
		return diferencia;
	}
}
