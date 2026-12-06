package com.librosmario.pedidos.payload;

import java.time.LocalDateTime;

/**
 * Una linea vendida de una cuenta de proveedor que todavia no se asigno a ninguna factura: de
 * mostrador (origen VENTA, itemId = VentaItem.id) o vendida en consignacion por un comercio
 * (origen CONSIGNACION, itemId = RemitoItem.id, comercio con el nombre de quien la vendio).
 */
public class PendienteFacturarDTO {

	public static final String ORIGEN_VENTA = "VENTA";
	public static final String ORIGEN_CONSIGNACION = "CONSIGNACION";

	private final String origen;
	private final Integer itemId;
	private final String comercio;
	private final LocalDateTime fechaVenta;
	private final String libro;
	private final String isbn;
	private final Integer cantidad;
	private final Double precio;
	private final Double margenPct;
	private final double montoAFacturar;

	public PendienteFacturarDTO(String origen, Integer itemId, String comercio, LocalDateTime fechaVenta,
			String libro, String isbn, Integer cantidad, Double precio, Double margenPct, double montoAFacturar) {
		this.origen = origen;
		this.itemId = itemId;
		this.comercio = comercio;
		this.fechaVenta = fechaVenta;
		this.libro = libro;
		this.isbn = isbn;
		this.cantidad = cantidad;
		this.precio = precio;
		this.margenPct = margenPct;
		this.montoAFacturar = montoAFacturar;
	}

	public String getOrigen() {
		return origen;
	}

	public Integer getItemId() {
		return itemId;
	}

	public String getComercio() {
		return comercio;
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
