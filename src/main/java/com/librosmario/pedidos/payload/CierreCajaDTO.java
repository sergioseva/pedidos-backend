package com.librosmario.pedidos.payload;

import java.util.List;

/**
 * Lo contado (si ya se cargo algo para este mes) contra lo que el sistema calcula que deberia
 * haber en cada cuenta. Nada de lo calculado se guarda: se recalcula siempre (ver SaldoCajaService).
 *
 * Lo calculado es un saldo, no lo que se movio en el mes: arranca de lo contado en el cierre
 * anterior guardado (`cierreBase`) o de un saldo inicial cargado (`saldoInicialFecha`). Sin
 * ninguno de los dos no hay de donde partir, y entonces
 * `saldoTeorico` y `diferencia` vienen null: comparar lo contado contra solo los movimientos del
 * mes daba un "sobra" igual a la plata que ya habia el dia 1.
 *
 * Los dolares se cuentan pero no se calculan (son plata aparte, no entran por ventas ni salen por
 * gastos), asi que quedan fuera del total contado y de la diferencia.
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
	/** yyyy-MM del cierre del que parten los saldos, o null. */
	private final String cierreBase;
	/** yyyy-MM-dd del saldo inicial del que parten los saldos, o null. */
	private final String saldoInicialFecha;
	/** yyyy-MM-dd desde cuando se compara: el dia 1, o el saldo inicial si cae dentro del mes. */
	private final String desde;
	private final List<SaldoCuentaDTO> cuentas;
	/** Lo movido en el mes sin medio de pago: existe, pero no cae en ninguna cuenta. */
	private final double sinCuenta;
	/** Efectivo + banco + Mercado Pago (sin dolares). */
	private final double totalContado;
	private final Double saldoTeorico;
	/** Positiva: sobra. Negativa: falta. Null sin cierre anterior o sin nada contado. */
	private final Double diferencia;

	public CierreCajaDTO(String mes, Double efectivo, Double banco, Double mercadopago, Double dolares,
			String observaciones, boolean guardado, String cierreBase, String saldoInicialFecha, String desde,
			List<SaldoCuentaDTO> cuentas, double sinCuenta) {
		this.mes = mes;
		this.efectivo = efectivo;
		this.banco = banco;
		this.mercadopago = mercadopago;
		this.dolares = dolares;
		this.observaciones = observaciones;
		this.guardado = guardado;
		this.cierreBase = cierreBase;
		this.saldoInicialFecha = saldoInicialFecha;
		this.desde = desde;
		this.cuentas = cuentas;
		this.sinCuenta = sinCuenta;
		this.totalContado = redondear(nz(efectivo) + nz(banco) + nz(mercadopago));
		this.saldoTeorico = cierreBase == null && saldoInicialFecha == null ? null
				: redondear(cuentas.stream().mapToDouble(c -> c.getSaldoFinal()).sum());
		this.diferencia = saldoTeorico == null || !guardado ? null : redondear(totalContado - saldoTeorico);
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

	public String getCierreBase() {
		return cierreBase;
	}

	public String getSaldoInicialFecha() {
		return saldoInicialFecha;
	}

	public String getDesde() {
		return desde;
	}

	public List<SaldoCuentaDTO> getCuentas() {
		return cuentas;
	}

	public double getSinCuenta() {
		return sinCuenta;
	}

	public double getTotalContado() {
		return totalContado;
	}

	public Double getSaldoTeorico() {
		return saldoTeorico;
	}

	public Double getDiferencia() {
		return diferencia;
	}
}
