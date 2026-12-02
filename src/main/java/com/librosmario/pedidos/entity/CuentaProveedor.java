package com.librosmario.pedidos.entity;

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
 * Relacion comercial con una distribuidora que vende primero y factura despues: no hay remito ni
 * stock de por medio, se vende el libro (ver {@link VentaItem#getCuentaProveedor()}) y recien mas
 * adelante llega la {@link Factura} real. Esta cuenta solo guarda el margen por defecto que se le
 * completa a un VentaItem al vender, corregible linea por linea.
 *
 * Una distribuidora puede tener mas de una cuenta: Catapulta factura con un margen distinto
 * segun a nombre de quien va la factura (Sergio o Natalia), asi que titular distingue esas dos
 * cuentas. La mayoria de las distribuidoras no lo necesita y queda en null, que vale "cuenta
 * compartida, sin distincion de titular".
 */
@Entity
@Table(name="cp_cuenta_proveedor")
public class CuentaProveedor {

	public static final String TITULAR_SERGIO = "SERGIO";
	public static final String TITULAR_NATALIA = "NATALIA";

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name="cp_cuenta_proveedor_k")
	private Integer id;

	@ManyToOne(cascade= {CascadeType.PERSIST, CascadeType.MERGE,
			CascadeType.DETACH, CascadeType.REFRESH})
	@JoinColumn(name="cp_distribuidora_ed")
	private Distribuidora distribuidora;

	@Column(name="cp_titular", length=20)
	private String titular;

	/**
	 * Porcentaje que la libreria se queda de cada venta (0-100): el resto es lo que le
	 * corresponde a la distribuidora. Se copia al remito de venta al liquidar para que
	 * renegociarlo despues no reescriba la plata de una liquidacion ya emitida -- igual que
	 * Comercio.comision con los remitos de venta a comercios, solo que aca el que se queda un
	 * porcentaje es la libreria y no el destinatario del remito.
	 */
	@Column(name="cp_margen")
	private Double margen;

	@Column(name="cp_activa")
	private boolean activa = true;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public Distribuidora getDistribuidora() {
		return distribuidora;
	}

	public void setDistribuidora(Distribuidora distribuidora) {
		this.distribuidora = distribuidora;
	}

	public String getTitular() {
		return titular;
	}

	public void setTitular(String titular) {
		this.titular = titular;
	}

	public Double getMargen() {
		return margen;
	}

	public void setMargen(Double margen) {
		this.margen = margen;
	}

	public boolean isActiva() {
		return activa;
	}

	public void setActiva(boolean activa) {
		this.activa = activa;
	}
}
