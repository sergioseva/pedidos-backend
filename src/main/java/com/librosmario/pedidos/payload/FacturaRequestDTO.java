package com.librosmario.pedidos.payload;

/**
 * Alta de una factura de proveedor. Las fechas viajan como String ("yyyy-MM-dd") y no como Date:
 * Jackson deserializa un Date a medianoche UTC, y con el JVM en America/Argentina/Buenos_Aires
 * eso corre la fecha medio dia para atras -- mismo problema ya resuelto en Gasto y MovimientoSocio.
 */
public class FacturaRequestDTO {

	private Integer cuentaProveedorId;
	private String numero;
	private String fecha;
	private String vencimiento;
	private Double monto;

	public Integer getCuentaProveedorId() {
		return cuentaProveedorId;
	}

	public void setCuentaProveedorId(Integer cuentaProveedorId) {
		this.cuentaProveedorId = cuentaProveedorId;
	}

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
