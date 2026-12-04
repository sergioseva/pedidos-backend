package com.librosmario.pedidos.payload;

/**
 * Correccion de los datos de una factura que todavia no se pago: numero, fechas, monto y tipo
 * (consignacion o compra en firme). No incluye el destinatario (cuentaProveedorId) -- ese es
 * estructural, y cambiarlo despues de cargada dejaria libros ya asignados apuntando a otra
 * cuenta. El tipo si se puede corregir (ver FacturaService#update para el resguardo con libros
 * ya asignados). Mismo motivo que FacturaRequestDTO para que las fechas viajen como String.
 */
public class FacturaUpdateDTO {

	private String numero;
	private String fecha;
	private String vencimiento;
	private Double monto;
	private String tipo;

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

	public String getTipo() {
		return tipo;
	}

	public void setTipo(String tipo) {
		this.tipo = tipo;
	}
}
