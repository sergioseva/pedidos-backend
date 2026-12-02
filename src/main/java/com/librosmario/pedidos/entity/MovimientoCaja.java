package com.librosmario.pedidos.entity;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un movimiento de caja cargado a mano: un ingreso o un egreso que no es una venta de mostrador
 * (un deposito, un retiro para el banco, un ajuste). Reemplaza la hoja de "caja" del Excel, donde
 * se anotaba cada movimiento uno por uno.
 *
 * Las ventas NO generan una fila aca: su aporte a la caja se calcula en el momento a partir de
 * {@code ve_venta}, igual que el saldo de consignacion nunca se guarda. Esta tabla es solo lo que
 * no sale de ninguna otra parte.
 *
 * Igual que MovimientoSocio: {@code monto} se guarda con el signo puesto (negativo en un EGRESO)
 * y queda congelado -- no hay UPDATE, un movimiento mal cargado se borra y se vuelve a cargar.
 */
@Entity
@Table(name = "mc_movimiento_caja")
public class MovimientoCaja {

	public static final String TIPO_INGRESO = "INGRESO";
	public static final String TIPO_EGRESO = "EGRESO";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "mc_movimiento_caja_k")
	private Integer id;

	@Column(name = "mc_fecha")
	private Date fecha;

	/** Uno de {@link MedioPago#VALORES}. */
	@Column(name = "mc_medio_pago", length = 40)
	private String medioPago;

	@Column(name = "mc_tipo", length = 20)
	private String tipo;

	/** Ya con el signo puesto: negativo en un EGRESO, positivo en un INGRESO. */
	@Column(name = "mc_monto")
	private Double monto;

	@Column(name = "mc_detalle")
	private String detalle;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public Date getFecha() {
		return fecha;
	}

	public void setFecha(Date fecha) {
		this.fecha = fecha;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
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
}
