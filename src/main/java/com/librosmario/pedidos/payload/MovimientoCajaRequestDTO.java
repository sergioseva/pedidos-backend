package com.librosmario.pedidos.payload;

/**
 * Lo que la pantalla manda al cargar un movimiento de caja. `fecha` viaja como String y no como
 * la fecha de la entidad: Jackson deserializa un Date a partir de un 'yyyy-MM-dd' como medianoche
 * UTC, y este servidor corre en America/Argentina/Buenos_Aires (UTC-3) -- "2026-12-02" habria
 * llegado convertido al 1 de diciembre. Mismo motivo que CierreCajaRequestDTO.
 */
public class MovimientoCajaRequestDTO {

	private String fecha;
	private String medioPago;
	private String tipo;
	private Double monto;
	private String detalle;

	public String getFecha() {
		return fecha;
	}

	public void setFecha(String fecha) {
		this.fecha = fecha;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
	}

	public String getTipo() {
		return tipo;
	}

	public void setTipo(String tipo) {
		this.tipo = tipo;
	}

	public Double getMonto() {
		return monto;
	}

	public void setMonto(Double monto) {
		this.monto = monto;
	}

	public String getDetalle() {
		return detalle;
	}

	public void setDetalle(String detalle) {
		this.detalle = detalle;
	}
}
