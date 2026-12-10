package com.librosmario.pedidos.payload;

/** Lo que manda la pantalla al cargar un saldo inicial. `fecha` va como yyyy-MM-dd. */
public class SaldoInicialCajaRequestDTO {

	private String fecha;
	private Double efectivo;
	private Double banco;
	private Double mercadopago;
	private String observaciones;

	public String getFecha() {
		return fecha;
	}

	public void setFecha(String fecha) {
		this.fecha = fecha;
	}

	public Double getEfectivo() {
		return efectivo;
	}

	public void setEfectivo(Double efectivo) {
		this.efectivo = efectivo;
	}

	public Double getBanco() {
		return banco;
	}

	public void setBanco(Double banco) {
		this.banco = banco;
	}

	public Double getMercadopago() {
		return mercadopago;
	}

	public void setMercadopago(Double mercadopago) {
		this.mercadopago = mercadopago;
	}

	public String getObservaciones() {
		return observaciones;
	}

	public void setObservaciones(String observaciones) {
		this.observaciones = observaciones;
	}
}
