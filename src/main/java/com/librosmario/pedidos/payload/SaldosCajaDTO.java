package com.librosmario.pedidos.payload;

import java.util.List;

/** Los saldos por cuenta de un periodo de la pantalla Caja. */
public class SaldosCajaDTO {

	/** yyyy-MM del cierre de caja del que parten los saldos; null si no hay ninguno anterior. */
	private final String cierreBase;
	private final List<SaldoCuentaDTO> cuentas;
	/** Lo movido sin medio de pago en el periodo: no cae en ninguna cuenta. */
	private final double sinCuenta;

	public SaldosCajaDTO(String cierreBase, List<SaldoCuentaDTO> cuentas, double sinCuenta) {
		this.cierreBase = cierreBase;
		this.cuentas = cuentas;
		this.sinCuenta = sinCuenta;
	}

	public String getCierreBase() {
		return cierreBase;
	}

	public List<SaldoCuentaDTO> getCuentas() {
		return cuentas;
	}

	public double getSinCuenta() {
		return sinCuenta;
	}
}
