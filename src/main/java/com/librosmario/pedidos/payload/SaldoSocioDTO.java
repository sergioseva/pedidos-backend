package com.librosmario.pedidos.payload;

/**
 * El saldo de un socio: positivo si el negocio le debe a el, negativo si retiro de mas. Se
 * calcula en el momento, nunca se guarda -- igual que el saldo de consignacion.
 */
public class SaldoSocioDTO {

	private final String socio;
	private final double saldo;

	public SaldoSocioDTO(String socio, Double saldo) {
		this.socio = socio;
		this.saldo = saldo == null ? 0d : saldo;
	}

	public String getSocio() {
		return socio;
	}

	public double getSaldo() {
		return saldo;
	}
}
