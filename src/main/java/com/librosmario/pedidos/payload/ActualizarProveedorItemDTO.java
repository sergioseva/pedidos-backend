package com.librosmario.pedidos.payload;

/** Null en cuentaProveedorId vuelve el item a "stock propio". */
public class ActualizarProveedorItemDTO {

	private Integer cuentaProveedorId;

	public Integer getCuentaProveedorId() {
		return cuentaProveedorId;
	}

	public void setCuentaProveedorId(Integer cuentaProveedorId) {
		this.cuentaProveedorId = cuentaProveedorId;
	}
}
