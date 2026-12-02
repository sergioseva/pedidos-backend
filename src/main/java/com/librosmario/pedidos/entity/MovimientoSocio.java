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
 * Un movimiento en la cuenta corriente de un socio: retira caja para uso propio, aporta plata al
 * negocio, paga algo con plata propia que le corresponde al negocio, o compensa un retiro
 * anterior. Reemplaza "PAGAR GABRIEL / MIS ADELANTOS".
 *
 * El saldo de un socio nunca se guarda: es la suma de sus {@code monto}, igual que el saldo de
 * consignacion. Por eso {@code monto} se guarda ya con el signo puesto -- negativo para un
 * RETIRO, positivo para todo lo demas -- y queda congelado para siempre: no hay UPDATE sobre un
 * movimiento ya creado, solo alta y baja. Si algo se cargo mal, se borra y se vuelve a cargar; la
 * misma logica de "nunca reescribir plata ya asentada" que rige ri_precio y re_comision.
 */
@Entity
@Table(name="ms_movimiento_socio")
public class MovimientoSocio {

	public static final String SOCIO_GABRIEL = "GABRIEL";
	public static final String SOCIO_SERGIO = "SERGIO";
	public static final String SOCIO_NATALIA = "NATALIA";

	public static final Set<String> SOCIOS = Set.of(SOCIO_GABRIEL, SOCIO_SERGIO, SOCIO_NATALIA);

	/** El socio retira caja del negocio para uso propio. Se guarda en negativo. */
	public static final String TIPO_RETIRO = "RETIRO";
	/** El socio pone plata propia en el negocio. */
	public static final String TIPO_APORTE = "APORTE";
	/** El socio paga, con plata propia, algo que le corresponde al negocio o a otro socio. */
	public static final String TIPO_PAGO_POR_CUENTA_DE = "PAGO_POR_CUENTA_DE";
	/** Cierra totalmente o en parte un retiro anterior. */
	public static final String TIPO_COMPENSACION = "COMPENSACION";

	public static final Set<String> TIPOS = Set.of(TIPO_RETIRO, TIPO_APORTE, TIPO_PAGO_POR_CUENTA_DE,
			TIPO_COMPENSACION);

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name="ms_movimiento_socio_k")
	private Integer id;

	@Column(name="ms_fecha")
	private Date fecha;

	@Column(name="ms_socio", length=20)
	private String socio;

	@Column(name="ms_tipo", length=20)
	private String tipo;

	/** Ya con el signo puesto: negativo en un retiro, positivo en todo lo demas. Ver la nota de clase. */
	@Column(name="ms_monto")
	private Double monto;

	@Column(name="ms_detalle")
	private String detalle;

	/**
	 * Uno de {@link MedioPago#VALORES}, solo en RETIRO y APORTE: son los dos tipos que mueven
	 * plata real de la caja del negocio (ver la nota de clase de arriba). En COMPENSACION y
	 * PAGO_POR_CUENTA_DE queda en null a proposito, los fuerza el servicio.
	 */
	@Column(name="ms_medio_pago", length=40)
	private String medioPago;

	/** Solo descriptivo (p.ej. "a nombre de Natalia" en un PAGO_POR_CUENTA_DE): no mueve otro saldo. */
	@Column(name="ms_contraparte", length=20)
	private String contraparte;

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

	public String getSocio() {
		return socio;
	}

	public void setSocio(String socio) {
		this.socio = socio;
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

	public String getContraparte() {
		return contraparte;
	}

	public void setContraparte(String contraparte) {
		this.contraparte = contraparte;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
	}
}
