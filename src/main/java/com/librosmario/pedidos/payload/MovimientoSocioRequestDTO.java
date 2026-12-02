package com.librosmario.pedidos.payload;

/**
 * Lo que la pantalla manda al cargar un movimiento de socio. `fecha` viaja como String y no como
 * la fecha de la entidad: Jackson deserializa un Date a partir de un 'yyyy-MM-dd' como medianoche
 * UTC, y este servidor corre en America/Argentina/Buenos_Aires (UTC-3). Mismo motivo que
 * CierreCajaRequestDTO y MovimientoCajaRequestDTO -- y aca importa todavia mas, porque ahora
 * retiros y aportes tienen que caer en el dia correcto para el resumen de Caja.
 */
public class MovimientoSocioRequestDTO {

	private String fecha;
	private String socio;
	private String tipo;
	private Double monto;
	private String detalle;
	private String contraparte;
	private String medioPago;

	public String getFecha() {
		return fecha;
	}

	public void setFecha(String fecha) {
		this.fecha = fecha;
	}

	public String getSocio() {
		return socio;
	}

	public void setSocio(String socio) {
		this.socio = socio;
	}

	public String getTipo() {
		return tipo;
	}

	public void setTipo(String tipo) {
		this.tipo = tipo;
	}

	public Double getMonto() {
		return monto;
	}

	public void setMonto(Double monto) {
		this.monto = monto;
	}

	public String getDetalle() {
		return detalle;
	}

	public void setDetalle(String detalle) {
		this.detalle = detalle;
	}

	public String getContraparte() {
		return contraparte;
	}

	public void setContraparte(String contraparte) {
		this.contraparte = contraparte;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
	}
}
