package com.librosmario.pedidos.payload;

/**
 * Cuenta de proveedor nueva para un titulo que un comercio tiene en consignacion, igual que
 * ActualizacionPrecioDTO pero para la cuenta: corrige lo ya entregado antes de que exista esta
 * cuenta, o antes de que la libreria supiera de que cuenta era, sin reabrir el remito de entrega.
 * cuentaProveedorId null vuelve el titulo a stock propio.
 */
public class ActualizacionCuentaProveedorDTO {

	private Integer comercioId;
	private String isbn;
	private String nombreLibro;
	private Integer cuentaProveedorId;
	/** Si no se manda, se completa con el default de la cuenta. Sin efecto si cuentaProveedorId es null. */
	private Double margenPct;

	public Integer getComercioId() {
		return comercioId;
	}

	public void setComercioId(Integer comercioId) {
		this.comercioId = comercioId;
	}

	public String getIsbn() {
		return isbn;
	}

	public void setIsbn(String isbn) {
		this.isbn = isbn;
	}

	public String getNombreLibro() {
		return nombreLibro;
	}

	public void setNombreLibro(String nombreLibro) {
		this.nombreLibro = nombreLibro;
	}

	public Integer getCuentaProveedorId() {
		return cuentaProveedorId;
	}

	public void setCuentaProveedorId(Integer cuentaProveedorId) {
		this.cuentaProveedorId = cuentaProveedorId;
	}

	public Double getMargenPct() {
		return margenPct;
	}

	public void setMargenPct(Double margenPct) {
		this.margenPct = margenPct;
	}
}
