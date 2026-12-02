package com.librosmario.pedidos.payload;

import java.time.LocalDateTime;

/** Una linea vendida de una cuenta de proveedor que todavia no se asigno a ninguna factura. */
public class PendienteFacturarDTO {

	private final Integer ventaItemId;
	private final LocalDateTime fechaVenta;
	private final String libro;
	private final String isbn;
	private final Integer cantidad;
	private final Double precio;
	private final Double margenPct;
	private final double montoAFacturar;

	public PendienteFacturarDTO(Integer ventaItemId, LocalDateTime fechaVenta, String libro, String isbn,
			Integer cantidad, Double precio, Double margenPct, double montoAFacturar) {
		this.ventaItemId = ventaItemId;
		this.fechaVenta = fechaVenta;
		this.libro = libro;
		this.isbn = isbn;
		this.cantidad = cantidad;
		this.precio = precio;
		this.margenPct = margenPct;
		this.montoAFacturar = montoAFacturar;
	}

	public Integer getVentaItemId() {
		return ventaItemId;
	}

	public LocalDateTime getFechaVenta() {
		return fechaVenta;
	}

	public String getLibro() {
		return libro;
	}

	public String getIsbn() {
		return isbn;
	}

	public Integer getCantidad() {
		return cantidad;
	}

	public Double getPrecio() {
		return precio;
	}

	public Double getMargenPct() {
		return margenPct;
	}

	public double getMontoAFacturar() {
		return montoAFacturar;
	}
}
