package com.librosmario.pedidos.payload;

/**
 * Null en cuentaProveedorId vuelve el item a "stock propio". Null en margenPct deja que se
 * complete con el default de la cuenta; si viene con valor, pisa ese default.
 */
public class ActualizarProveedorItemDTO {

	private Integer cuentaProveedorId;
	private Double margenPct;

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
