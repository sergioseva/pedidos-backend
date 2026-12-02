package com.librosmario.pedidos.payload;

/**
 * Lo que la pantalla manda al guardar un cierre. `mes` viaja como String y no como la fecha de la
 * entidad a proposito: Jackson deserializa un Date a partir de un 'yyyy-MM-dd' como medianoche
 * UTC, y este servidor corre en America/Argentina/Buenos_Aires (UTC-3) -- "2025-12-01" habria
 * llegado convertido al 30 de noviembre. El mismo motivo por el que RemitoService, GastoService y
 * MovimientoSocioService reciben las fechas de busqueda como String y las parsean ellos mismos.
 */
public class CierreCajaRequestDTO {

	private String mes;
	private Double efectivo;
	private Double banco;
	private Double mercadopago;
	private Double dolares;
	private String observaciones;

	public String getMes() {
		return mes;
	}

	public void setMes(String mes) {
		this.mes = mes;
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

	public Double getDolares() {
		return dolares;
	}

	public void setDolares(Double dolares) {
		this.dolares = dolares;
	}

	public String getObservaciones() {
		return observaciones;
	}

	public void setObservaciones(String observaciones) {
		this.observaciones = observaciones;
	}
}
