package com.librosmario.pedidos.entity;

import java.time.LocalDate;
import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Lo que habia en cada cuenta al EMPEZAR un dia (antes de cualquier movimiento de ese dia). Sirve
 * para arrancar el control de caja en cualquier fecha: un cierre de caja solo puede ser punto de
 * partida a fin de mes, y el sistema empezo a usarse a mitad de diciembre de 2026.
 *
 * Como el cierre, es lo unico que se guarda: el saldo de los dias siguientes se calcula
 * (SaldoCajaService). Una fila por fecha.
 */
@Entity
@Table(name = "si_saldo_inicial", uniqueConstraints = @UniqueConstraint(name = "uk_si_fecha", columnNames = "si_fecha"))
public class SaldoInicialCaja {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "si_saldo_inicial_k")
	private Integer id;

	@Column(name = "si_fecha", nullable = false)
	private LocalDate fecha;

	@Column(name = "si_efectivo", nullable = false)
	private Double efectivo;

	@Column(name = "si_banco", nullable = false)
	private Double banco;

	@Column(name = "si_mercadopago", nullable = false)
	private Double mercadopago;

	@Column(name = "si_observaciones", length = 500)
	private String observaciones;

	@Column(name = "si_fecha_registro")
	private Date fechaRegistro;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public LocalDate getFecha() {
		return fecha;
	}

	public void setFecha(LocalDate fecha) {
		this.fecha = fecha;
	}

	public Double getEfectivo() {
		return efectivo;
	}

	public void setEfectivo(Double efectivo) {
		this.efectivo = efectivo;
	}

	public Double getBanco() {
		return banco;
	}

	public void setBanco(Double banco) {
		this.banco = banco;
	}

	public Double getMercadopago() {
		return mercadopago;
	}

	public void setMercadopago(Double mercadopago) {
		this.mercadopago = mercadopago;
	}

	public String getObservaciones() {
		return observaciones;
	}

	public void setObservaciones(String observaciones) {
		this.observaciones = observaciones;
	}

	public Date getFechaRegistro() {
		return fechaRegistro;
	}

	public void setFechaRegistro(Date fechaRegistro) {
		this.fechaRegistro = fechaRegistro;
	}
}
