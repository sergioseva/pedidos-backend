package com.librosmario.pedidos.entity;

import java.util.Date;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * La factura real que una distribuidora le manda a la libreria por los libros que ya vendio,
 * de las que ella vende primero y le facturan despues (ver {@link VentaItem#getCuentaProveedor()}).
 *
 * No hay remito ni stock de por medio: la distribuidora manda los libros sin que el sistema lo
 * registre, se vende, y recien cuando llega esta factura hay una deuda real con fecha de pago.
 */
@Entity
@Table(name = "fa_factura")
public class Factura {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "fa_factura_k")
	private Integer id;

	@ManyToOne(cascade = {CascadeType.PERSIST, CascadeType.MERGE, CascadeType.DETACH, CascadeType.REFRESH})
	@JoinColumn(name = "fa_cuenta_proveedor_cp")
	private CuentaProveedor cuentaProveedor;

	@Column(name = "fa_numero")
	private String numero;

	@Column(name = "fa_fecha")
	private Date fecha;

	@Column(name = "fa_vencimiento")
	private Date vencimiento;

	@Column(name = "fa_monto")
	private Double monto;

	@Column(name = "fa_pagada")
	private boolean pagada = false;

	@Column(name = "fa_fecha_pago")
	private Date fechaPago;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public CuentaProveedor getCuentaProveedor() {
		return cuentaProveedor;
	}

	public void setCuentaProveedor(CuentaProveedor cuentaProveedor) {
		this.cuentaProveedor = cuentaProveedor;
	}

	public String getNumero() {
		return numero;
	}

	public void setNumero(String numero) {
		this.numero = numero;
	}

	public Date getFecha() {
		return fecha;
	}

	public void setFecha(Date fecha) {
		this.fecha = fecha;
	}

	public Date getVencimiento() {
		return vencimiento;
	}

	public void setVencimiento(Date vencimiento) {
		this.vencimiento = vencimiento;
	}

	public Double getMonto() {
		return monto;
	}

	public void setMonto(Double monto) {
		this.monto = monto;
	}

	public boolean isPagada() {
		return pagada;
	}

	public void setPagada(boolean pagada) {
		this.pagada = pagada;
	}

	public Date getFechaPago() {
		return fechaPago;
	}

	public void setFechaPago(Date fechaPago) {
		this.fechaPago = fechaPago;
	}
}
