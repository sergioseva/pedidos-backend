package com.librosmario.pedidos.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * La parte de una venta que se pago con un medio que no es el principal (V35). Lo del principal no
 * se guarda: es lo cobrado menos la suma de estas partes ({@link Venta#getMontoMedioPrincipal()}).
 */
@Entity
@Table(name = "vp_venta_pago", uniqueConstraints = @UniqueConstraint(name = "uk_vp_venta_medio",
		columnNames = { "vp_venta_ve", "vp_medio_pago" }))
public class VentaPago {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "vp_venta_pago_k")
	private Integer id;

	@JsonIgnore
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "vp_venta_ve", nullable = false, updatable = false)
	private Venta venta;

	/** Uno de {@link MedioPago#VALORES}, distinto del principal y del resto de las partes. */
	@Column(name = "vp_medio_pago", length = 40, nullable = false)
	private String medioPago;

	@Column(name = "vp_monto", nullable = false)
	private Double monto;

	public VentaPago() {
	}

	public VentaPago(String medioPago, Double monto) {
		this.medioPago = medioPago;
		this.monto = monto;
	}

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public Venta getVenta() {
		return venta;
	}

	public void setVenta(Venta venta) {
		this.venta = venta;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
	}

	public Double getMonto() {
		return monto;
	}

	public void setMonto(Double monto) {
		this.monto = monto;
	}
}
