package com.librosmario.pedidos.payload;

/**
 * Lo contado (si ya se cargo algo para este mes) contra lo que el sistema calcula que deberia
 * haber. `saldoTeorico` y `diferencia` nunca se guardan: se recalculan siempre a partir de
 * Venta, Recibo, Gasto y MovimientoSocio.
 */
public class CierreCajaDTO {

	private final String mes;
	private final Double efectivo;
	private final Double banco;
	private final Double mercadopago;
	private final Double dolares;
	private final String observaciones;
	/** Si ya hay algo cargado para este mes, o la pantalla arranca en blanco. */
	private final boolean guardado;
	private final double totalContado;
	private final double saldoTeorico;
	/** Positiva: sobra. Negativa: falta. */
	private final double diferencia;

	public CierreCajaDTO(String mes, Double efectivo, Double banco, Double mercadopago, Double dolares,
			String observaciones, boolean guardado, double saldoTeorico) {
		this.mes = mes;
		this.efectivo = efectivo;
		this.banco = banco;
		this.mercadopago = mercadopago;
		this.dolares = dolares;
		this.observaciones = observaciones;
		this.guardado = guardado;
		this.totalContado = redondear(nz(efectivo) + nz(banco) + nz(mercadopago) + nz(dolares));
		this.saldoTeorico = saldoTeorico;
		// Redondeado: restar dos valores ya redondeados puede arrastrar un resto de punto
		// flotante (122749.35 - (-822749.35) = 122749.34999999998) que un round() de mas corrige.
		this.diferencia = redondear(this.totalContado - saldoTeorico);
	}

	private static double nz(Double valor) {
		return valor == null ? 0d : valor;
	}

	private static double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}

	public String getMes() {
		return mes;
	}

	public Double getEfectivo() {
		return efectivo;
	}

	public Double getBanco() {
		return banco;
	}

	public Double getMercadopago() {
		return mercadopago;
	}

	public Double getDolares() {
		return dolares;
	}

	public String getObservaciones() {
		return observaciones;
	}

	public boolean isGuardado() {
		return guardado;
	}

	public double getTotalContado() {
		return totalContado;
	}

	public double getSaldoTeorico() {
		return saldoTeorico;
	}

	public double getDiferencia() {
		return diferencia;
	}
}
