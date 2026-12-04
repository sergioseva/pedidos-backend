package com.librosmario.pedidos.entity;

import java.util.Date;
import java.util.Set;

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
 * Una factura real de una {@link #cuentaProveedor}, de dos tipos segun {@link #tipo} -- la misma
 * cuenta puede facturar de las dos formas segun la factura, nunca es una propiedad fija de la
 * cuenta:
 *
 * <ul>
 * <li>{@link #TIPO_CONSIGNACION}: la distribuidora vende primero y factura despues (ver
 * {@link VentaItem#getCuentaProveedor()}). No hay remito ni stock de por medio; recien con esta
 * factura hay una deuda real. Los libros vendidos de esa cuenta se le asignan desde "Pendientes
 * de Facturar".</li>
 * <li>{@link #TIPO_COMPRA}: mercaderia comprada en firme para quedar en stock propio. No hay
 * libros para asignarle, y al pagarla se registra un {@link Gasto} de categoria
 * {@link Gasto#CATEGORIA_MERCADERIA} por el mismo monto -- recien ahi sale plata real y se
 * descuenta de la ganancia. Una factura de consignacion no genera ese gasto: su ganancia ya se
 * reconoce al vender, por el margen del item.</li>
 * </ul>
 *
 * {@link #notaCredito} es ortogonal al tipo: una nota de credito de cualquiera de los dos reduce
 * la deuda en vez de sumarla, y no se paga ni se le asignan libros -- queda aplicada apenas se
 * carga. El signo lo pone quien suma (ver FacturasProveedorComponent.deudaTotal en el frontend);
 * {@link #monto} siempre se guarda positivo, como el de una factura comun.
 */
@Entity
@Table(name = "fa_factura")
public class Factura {

	public static final String TIPO_CONSIGNACION = "CONSIGNACION";
	public static final String TIPO_COMPRA = "COMPRA";

	public static final Set<String> TIPOS = Set.of(TIPO_CONSIGNACION, TIPO_COMPRA);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "fa_factura_k")
	private Integer id;

	@Column(name = "fa_tipo")
	private String tipo;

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

	@Column(name = "fa_nota_credito", nullable = false)
	private boolean notaCredito;

	/**
	 * Solo tiene sentido en una nota de credito: si ya se la uso para cubrir parte de un pago
	 * real, o todavia esta pendiente de usar. Es una aclaracion manual (ver
	 * FacturaService#marcarAplicada) -- el sistema no la infiere de ningun pago en particular.
	 */
	@Column(name = "fa_aplicada", nullable = false)
	private boolean aplicada;

	/**
	 * Por que medio se pago, elegido recien al pagar (ver FacturaService#marcarPagada): hasta
	 * entonces es solo una deuda, no plata que haya salido por un medio en particular. Alimenta
	 * la columna "Facturas" de CajaService#resumen, igual que un retiro de socio o un movimiento
	 * manual de caja.
	 */
	@Column(name = "fa_medio_pago", length = 40)
	private String medioPago;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public String getTipo() {
		return tipo;
	}

	public void setTipo(String tipo) {
		this.tipo = tipo;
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

	public boolean isNotaCredito() {
		return notaCredito;
	}

	public void setNotaCredito(boolean notaCredito) {
		this.notaCredito = notaCredito;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
	}

	public boolean isAplicada() {
		return aplicada;
	}

	public void setAplicada(boolean aplicada) {
		this.aplicada = aplicada;
	}
}
