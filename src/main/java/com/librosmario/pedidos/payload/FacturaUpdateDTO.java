package com.librosmario.pedidos.payload;

/**
 * Correccion de los datos de una factura que todavia no se pago: numero, fechas y monto. No
 * incluye tipo ni destinatario (cuentaProveedorId/distribuidoraId) -- esos son estructurales, y
 * cambiarlos despues de cargada podria dejar libros ya asignados apuntando a una cuenta distinta.
 * Mismo motivo que FacturaRequestDTO para que las fechas viajen como String.
 */
public class FacturaUpdateDTO {

	private String numero;
	private String fecha;
	private String vencimiento;
	private Double monto;

	public String getNumero() {
		return numero;
	}

	public void setNumero(String numero) {
		this.numero = numero;
	}

	public String getFecha() {
		return fecha;
	}

	public void setFecha(String fecha) {
		this.fecha = fecha;
	}

	public String getVencimiento() {
		return vencimiento;
	}

	public void setVencimiento(String vencimiento) {
		this.vencimiento = vencimiento;
	}

	public Double getMonto() {
		return monto;
	}

	public void setMonto(Double monto) {
		this.monto = monto;
	}
}
