package com.librosmario.pedidos.payload;

/**
 * De que cuenta de proveedor es, HOY, un titulo que un comercio tiene en consignacion -- para que
 * la pantalla de estado de cuenta pueda mostrar la cuenta ya elegida (si la hay) junto a cada
 * fila, sin tener que adivinarla de nuevo. Solo se listan los titulos que tienen cuenta asignada;
 * uno de stock propio simplemente no aparece.
 */
public class CuentaProveedorDeConsignacionDTO {

	private final String isbn;
	private final String nombreLibro;
	private final Integer cuentaProveedorId;
	private final Double margenPct;

	public CuentaProveedorDeConsignacionDTO(String isbn, String nombreLibro, Integer cuentaProveedorId, Double margenPct) {
		this.isbn = isbn;
		this.nombreLibro = nombreLibro;
		this.cuentaProveedorId = cuentaProveedorId;
		this.margenPct = margenPct;
	}

	public String getIsbn() {
		return isbn;
	}

	public String getNombreLibro() {
		return nombreLibro;
	}

	public Integer getCuentaProveedorId() {
		return cuentaProveedorId;
	}

	public Double getMargenPct() {
		return margenPct;
	}
}
