package com.librosmario.pedidos.entity;

import java.util.Date;
import java.util.Set;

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
}
