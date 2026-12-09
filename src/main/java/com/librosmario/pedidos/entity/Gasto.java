package com.librosmario.pedidos.entity;

import java.util.Date;
import java.util.Set;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.librosmario.pedidos.config.FechaLocalDeserializer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un gasto real del negocio: sueldos, alquiler, impuestos, servicios, insumos, fletes, mercaderia
 * pagada. Nunca un retiro personal de un socio -- eso es un MovimientoSocio (fase 3), no un
 * Gasto. El costo de mercaderia comprada en firme entra aca recien cuando se paga de verdad, via
 * {@link FacturaCompraService#marcarPagada} -- antes de eso es solo una deuda en FacturaCompra,
 * sin plata real salida de la libreria todavia.
 */
@Entity
@Table(name="ga_gasto")
public class Gasto {

	public static final String CATEGORIA_SUELDOS = "SUELDOS";
	public static final String CATEGORIA_ALQUILER = "ALQUILER";
	public static final String CATEGORIA_IMPUESTOS = "IMPUESTOS";
	public static final String CATEGORIA_SERVICIOS = "SERVICIOS";
	public static final String CATEGORIA_INSUMOS = "INSUMOS";
	public static final String CATEGORIA_FLETES = "FLETES";
	public static final String CATEGORIA_MERCADERIA = "MERCADERIA";
	public static final String CATEGORIA_OTROS = "OTROS";

	public static final Set<String> CATEGORIAS = Set.of(CATEGORIA_SUELDOS, CATEGORIA_ALQUILER,
			CATEGORIA_IMPUESTOS, CATEGORIA_SERVICIOS, CATEGORIA_INSUMOS, CATEGORIA_FLETES, CATEGORIA_MERCADERIA,
			CATEGORIA_OTROS);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name="ga_gasto_k")
	private Integer id;

	@Column(name="ga_fecha")
	@JsonDeserialize(using = FechaLocalDeserializer.class)
	private Date fecha;

	@Column(name="ga_categoria", length=20)
	private String categoria;

	@Column(name="ga_monto")
	private Double monto;

	@Column(name="ga_detalle")
	private String detalle;

	/** Gastos fijos que se repiten mes a mes (alquiler, sueldos): solo informativo por ahora. */
	@Column(name="ga_recurrente")
	private boolean recurrente;

	/**
	 * De donde salio la plata (uno de {@link MedioPago#VALORES}): es lo que hace que el gasto
	 * descuente de esa cuenta en el resumen de Caja. Obligatorio en todo gasto cargado a mano;
	 * null solo en los gastos anteriores a V26, que no lo pedian, y en los que genera el pago de
	 * una factura (ver {@link #facturaId}).
	 */
	@Column(name="ga_medio_pago", length=40)
	private String medioPago;

	/**
	 * La factura de COMPRA cuyo pago genero este gasto, o null si se cargo a mano. Esa salida de
	 * plata ya figura en Caja por la columna de facturas pagadas, con el medio de la factura; por
	 * eso estos gastos nunca llevan medio propio y Caja los deja afuera -- contarlos de nuevo
	 * restaria el mismo pago dos veces.
	 */
	@Column(name="ga_factura_fa")
	private Integer facturaId;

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

	public String getCategoria() {
		return categoria;
	}

	public void setCategoria(String categoria) {
		this.categoria = categoria;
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

	public boolean isRecurrente() {
		return recurrente;
	}

	public void setRecurrente(boolean recurrente) {
		this.recurrente = recurrente;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
	}

	public Integer getFacturaId() {
		return facturaId;
	}

	public void setFacturaId(Integer facturaId) {
		this.facturaId = facturaId;
	}
}
