package com.librosmario.pedidos.entity;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Lo que Natalia contó a fin de mes -- efectivo, Banco Francés, Mercado Pago, dólares -- en los
 * cuatro lugares donde guarda la plata del negocio. Es lo UNICO que se guarda de un cierre: lo
 * que el sistema calcula que debería haber (`CierreCajaDTO.saldoTeorico`) nunca se persiste,
 * se recalcula siempre a partir de Venta, Remito, Gasto y MovimientoSocio -- igual que el saldo
 * de consignacion.
 *
 * Una fila por mes: volver a guardar el mismo mes actualiza la fila existente.
 */
@Entity
@Table(name="cc_cierre_caja", uniqueConstraints = @UniqueConstraint(name="uk_cc_mes", columnNames = "cc_mes"))
public class CierreCaja {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name="cc_cierre_caja_k")
	private Integer id;

	/** Primer dia del mes que se esta cerrando. */
	@Column(name="cc_mes")
	private Date mes;

	@Column(name="cc_efectivo")
	private Double efectivo;

	@Column(name="cc_banco")
	private Double banco;

	@Column(name="cc_mercadopago")
	private Double mercadopago;

	@Column(name="cc_dolares")
	private Double dolares;

	@Column(name="cc_observaciones")
	private String observaciones;

	@Column(name="cc_fecha_registro")
	private Date fechaRegistro;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public Date getMes() {
		return mes;
	}

	public void setMes(Date mes) {
		this.mes = mes;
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

	public Double getDolares() {
		return dolares;
	}

	public void setDolares(Double dolares) {
		this.dolares = dolares;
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

	/** Lo contado en los cuatro lugares. Null si todavia no se cargo nada para este mes. */
	public double getTotalContado() {
		return nz(efectivo) + nz(banco) + nz(mercadopago) + nz(dolares);
	}

	private double nz(Double valor) {
		return valor == null ? 0d : valor;
	}
}
