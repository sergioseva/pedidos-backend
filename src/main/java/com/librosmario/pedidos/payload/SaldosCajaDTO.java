package com.librosmario.pedidos.payload;

import java.util.List;

/** Los saldos por cuenta de un periodo de la pantalla Caja (ver SaldoCajaService.Saldos). */
public class SaldosCajaDTO {

	/** yyyy-MM del cierre de caja del que parten los saldos, o null. */
	private final String cierreBase;
	/** yyyy-MM-dd del saldo inicial del que parten los saldos, o null. */
	private final String saldoInicialFecha;
	/** yyyy-MM-dd desde cuando cuentan los movimientos: el inicio del periodo o el punto de partida. */
	private final String desde;
	private final List<SaldoCuentaDTO> cuentas;
	/** Lo movido sin medio de pago en el periodo: no cae en ninguna cuenta. */
	private final double sinCuenta;

	public SaldosCajaDTO(String cierreBase, String saldoInicialFecha, String desde, List<SaldoCuentaDTO> cuentas,
			double sinCuenta) {
		this.cierreBase = cierreBase;
		this.saldoInicialFecha = saldoInicialFecha;
		this.desde = desde;
		this.cuentas = cuentas;
		this.sinCuenta = sinCuenta;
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
}
