package com.librosmario.pedidos.payload;

/**
 * Alta de una factura: tipo (consignacion o compra en firme) y cuentaProveedorId, la cuenta
 * destinataria en los dos casos -- el mismo proveedor puede facturar de las dos formas segun la
 * cuenta que use (Librum-Sergio, Librum-Natalia), asi que la cuenta no depende del tipo. Las
 * fechas viajan como String ("yyyy-MM-dd") y no como Date: Jackson deserializa un Date a
 * medianoche UTC, y con el JVM en America/Argentina/Buenos_Aires eso corre la fecha medio dia
 * para atras -- mismo problema ya resuelto en Gasto y MovimientoSocio.
 */
public class FacturaRequestDTO {

	private String tipo;
	private Integer cuentaProveedorId;
	private String numero;
	private String fecha;
	private String vencimiento;
	private Double monto;
	private Boolean notaCredito;
	private Boolean aplicada;

	public String getTipo() {
		return tipo;
	}

	public void setTipo(String tipo) {
		this.tipo = tipo;
	}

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

	public Boolean getNotaCredito() {
		return notaCredito;
	}

	public void setNotaCredito(Boolean notaCredito) {
		this.notaCredito = notaCredito;
	}

	public Boolean getAplicada() {
		return aplicada;
	}

	public void setAplicada(Boolean aplicada) {
		this.aplicada = aplicada;
	}
}
