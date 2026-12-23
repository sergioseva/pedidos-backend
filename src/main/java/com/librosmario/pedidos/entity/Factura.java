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
import jakarta.persistence.Transient;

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
 * la deuda en vez de sumarla, y no se paga ni se le asignan libros. Se descuenta de una factura
 * puntual de la misma cuenta ({@link #aplicadaAFacturaId}): esa factura sale de Caja por su monto
 * menos sus notas de credito, porque es lo que de verdad se pago. El signo lo pone quien suma (ver
 * FacturasProveedorComponent.deudaTotal en el frontend); {@link #monto} siempre se guarda
 * positivo, como el de una factura comun.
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
	 * Solo en una nota de credito: si ya se la uso para cubrir parte de un pago. Desde V31 sigue a
	 * {@link #aplicadaAFacturaId} (true si y solo si apunta a una factura); las cargadas antes
	 * pueden quedar en true sin factura, con el tilde manual de entonces, hasta que se elija a cual.
	 */
	@Column(name = "fa_aplicada", nullable = false)
	private boolean aplicada;

	/**
	 * Solo en una nota de credito: la factura (de la misma cuenta) de cuyo pago se descuenta. Esa
	 * factura sale de Caja, y genera su Gasto si es de COMPRA, por su monto menos sus notas de
	 * credito (ver FacturaService#aplicarNotaCredito). Un id y no una relacion: la nota no navega
	 * nunca a la factura, y asi el JSON no arrastra una factura dentro de otra.
	 */
	@Column(name = "fa_aplicada_a_fa")
	private Integer aplicadaAFacturaId;

	/** En una factura: la suma de las notas de credito aplicadas. Lo completa FacturaService. */
	@Transient
	private double descuentoNotasCredito;

	/** En una factura: lo que suman los libros que ya tiene asignados. Lo completa FacturaService. */
	@Transient
	private double montoAsignado;

	/** En una nota de credito aplicada: el numero de la factura, para mostrarlo. Lo completa FacturaService. */
	@Transient
	private String aplicadaAFacturaNumero;

	/** En una nota de credito aplicada: si esa factura ya se pago (la nota ya se uso de verdad). */
	@Transient
	private boolean aplicadaAFacturaPagada;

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

	public Integer getAplicadaAFacturaId() {
		return aplicadaAFacturaId;
	}

	public void setAplicadaAFacturaId(Integer aplicadaAFacturaId) {
		this.aplicadaAFacturaId = aplicadaAFacturaId;
	}

	public double getDescuentoNotasCredito() {
		return descuentoNotasCredito;
	}

	public void setDescuentoNotasCredito(double descuentoNotasCredito) {
		this.descuentoNotasCredito = descuentoNotasCredito;
	}

	public double getMontoAsignado() {
		return montoAsignado;
	}

	public void setMontoAsignado(double montoAsignado) {
		this.montoAsignado = montoAsignado;
	}

	/** Lo que sale (o salio) de verdad al pagarla: el monto menos las notas de credito aplicadas. */
	public double getMontoAPagar() {
		return Math.round(((monto == null ? 0 : monto) - descuentoNotasCredito) * 100) / 100.0;
	}

	public String getAplicadaAFacturaNumero() {
		return aplicadaAFacturaNumero;
	}

	public void setAplicadaAFacturaNumero(String aplicadaAFacturaNumero) {
		this.aplicadaAFacturaNumero = aplicadaAFacturaNumero;
	}

	public boolean isAplicadaAFacturaPagada() {
		return aplicadaAFacturaPagada;
	}

	public void setAplicadaAFacturaPagada(boolean aplicadaAFacturaPagada) {
		this.aplicadaAFacturaPagada = aplicadaAFacturaPagada;
	}
}
