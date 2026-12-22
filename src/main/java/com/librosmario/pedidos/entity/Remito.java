package com.librosmario.pedidos.entity;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name="re_remito")
public class Remito {

	 /** Devolucion de libros a una distribuidora: el destinatario es {@link #re_distribuidora_ed}. */
	 public static final String TIPO_DEVOLUCION = "DEVOLUCION";

	 /** Entrega de libros en consignacion a un punto de venta: el destinatario es {@link #re_comercio_cm}. */
	 public static final String TIPO_CONSIGNACION = "CONSIGNACION";

	 /** Retiro de libros que el comercio no vendio y vuelven a la libreria. Descuenta saldo. */
	 public static final String TIPO_RETIRO = "RETIRO";

	 /** Libros que el comercio vendio y pasa a deber. Descuenta saldo y genera cobro. */
	 public static final String TIPO_VENTA_CONSIGNACION = "VENTA_CONSIGNACION";

	 /** Los tres tipos cuyo destinatario es un comercio. */
	 public static boolean esDeComercio(String tipo) {
		 return TIPO_CONSIGNACION.equals(tipo) || TIPO_RETIRO.equals(tipo)
				 || TIPO_VENTA_CONSIGNACION.equals(tipo);
	 }

	 @Id
	 @GeneratedValue(strategy=GenerationType.IDENTITY)
	 @Column(name="re_remito_k")
	 Integer re_remito_k;

	 @Column(name="re_fecha")
	 Date re_fecha;

	 @ManyToOne(cascade= {CascadeType.PERSIST, CascadeType.MERGE,
			 CascadeType.DETACH, CascadeType.REFRESH})
	 @JoinColumn(name="re_distribuidora_ed")
	 Distribuidora re_distribuidora_ed;

	 /**
	  * Destinatario de un remito de consignacion. Exactamente uno de {@code re_distribuidora_ed} y
	  * {@code re_comercio_cm} esta seteado, segun {@link #re_tipo}.
	  */
	 @ManyToOne(cascade= {CascadeType.PERSIST, CascadeType.MERGE,
			 CascadeType.DETACH, CascadeType.REFRESH})
	 @JoinColumn(name="re_comercio_cm")
	 Comercio re_comercio_cm;

	 /**
	  * {@link #TIPO_DEVOLUCION} o {@link #TIPO_CONSIGNACION}. Los remitos anteriores a la
	  * consignacion son todos devoluciones, de ahi el default.
	  */
	 @Column(name="re_tipo", length=40)
	 String re_tipo = TIPO_DEVOLUCION;

	 /**
	  * Comision del comercio (0-100) vigente al liquidar, solo en remitos de venta. Se congela
	  * aca en vez de leerse de Comercio para que renegociar el porcentaje no reescriba la plata
	  * de una liquidacion ya emitida.
	  */
	 @Column(name="re_comision")
	 Double re_comision;

	 /**
	  * Descuento en plata (no porcentaje) que se le hizo al comercio al liquidar, solo en remitos
	  * de venta: se resta del neto despues de la comision. Congelado igual que re_comision.
	  */
	 @Column(name="re_descuento")
	 Double re_descuento;

	 @Column(name="re_observaciones")
	 String re_observaciones;


	@OneToMany(mappedBy = "ri_remito_re", cascade= {CascadeType.PERSIST, CascadeType.MERGE,
			 CascadeType.DETACH, CascadeType.REFRESH})
	private List<RemitoItem> items;

	/**
	 * Los pagos del comercio, solo en remitos de venta: pueden ser varios, porque el comercio
	 * paga en partes. Viajan con el remito para que la consulta pueda distinguir lo cobrado de
	 * lo pendiente: sin esto no habria manera de encontrar lo que se debe para ir a cobrarlo.
	 * Solo lectura en JSON: los pagos se registran por su endpoint, nunca editando el remito.
	 */
	@OneToMany(mappedBy = "rc_remito_re")
	@OrderBy("rc_recibo_k ASC")
	@JsonProperty(access = JsonProperty.Access.READ_ONLY)
	private List<Recibo> recibos = new ArrayList<>();

	 public String getRe_observaciones() {
		return re_observaciones;
	}
	public void setRe_observaciones(String re_observaciones) {
		this.re_observaciones = re_observaciones;
	}


	public List<RemitoItem> getItems() {
		return items;
	}
	public void setItems(List<RemitoItem> items) {
		this.items = items;
	}
	public Integer getRe_remito_k() {
		return re_remito_k;
	}
	public void setRe_remito_k(Integer re_remito_k) {
		this.re_remito_k = re_remito_k;
	}
	public Date getRe_fecha() {
		return re_fecha;
	}
	public void setRe_fecha(Date re_fecha) {
		this.re_fecha = re_fecha;
	}
	public Distribuidora getRe_distribuidora_ed() {
		return re_distribuidora_ed;
	}
	public void setRe_distribuidora_ed(Distribuidora re_distribuidora_ed) {
		this.re_distribuidora_ed = re_distribuidora_ed;
	}
	public Comercio getRe_comercio_cm() {
		return re_comercio_cm;
	}
	public void setRe_comercio_cm(Comercio re_comercio_cm) {
		this.re_comercio_cm = re_comercio_cm;
	}
	public String getRe_tipo() {
		return re_tipo;
	}
	public void setRe_tipo(String re_tipo) {
		this.re_tipo = re_tipo;
	}
	public Double getRe_comision() {
		return re_comision;
	}
	public void setRe_comision(Double re_comision) {
		this.re_comision = re_comision;
	}

	public Double getRe_descuento() {
		return re_descuento;
	}
	public void setRe_descuento(Double re_descuento) {
		this.re_descuento = re_descuento;
	}

	public List<Recibo> getRecibos() {
		return recibos;
	}
	public void setRecibos(List<Recibo> recibos) {
		this.recibos = recibos;
	}

	/** Lo que el comercio ya pago de este remito, sumando todos sus recibos. */
	public double getCobrado() {
		if (recibos == null) {
			return 0d;
		}
		return redondear(recibos.stream().mapToDouble(r -> r.getRc_monto() == null ? 0d : r.getRc_monto()).sum());
	}

	/** Lo que el comercio todavia debe de este remito. Nunca negativo. */
	public double getSaldo() {
		return Math.max(0d, redondear(getNetoAPagar() - getCobrado()));
	}

	/**
	 * Pago cuando los recibos cubren el neto. Con un margen de medio centavo: el neto sale de
	 * aplicar un porcentaje y casi nunca es un numero redondo.
	 */
	public boolean isPagado() {
		return getSaldo() < TOLERANCIA_PAGO;
	}

	/** Medio centavo: por debajo de eso un saldo es redondeo, no deuda. */
	public static final double TOLERANCIA_PAGO = 0.005;

	private static double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}

	/**
	 * Lo que el comercio efectivamente paga: total de tapa menos la comision congelada, menos el
	 * descuento en plata si se le hizo uno. Nunca negativo.
	 */
	public double getNetoAPagar() {
		return Math.max(0d, getNetoSinDescuento() - (re_descuento == null ? 0d : re_descuento));
	}

	/** Total de tapa menos la comision: el tope de lo que se puede descontar. */
	public double getNetoSinDescuento() {
		double comision = re_comision == null ? 0d : re_comision;
		return getTotal() * (100d - comision) / 100d;
	}

	/** Total del remito, para no repetir la suma en cada consumidor. */
	public double getTotal() {
		if (items == null) {
			return 0d;
		}
		return items.stream()
				.mapToDouble(i -> (i.getRi_cantidad() == null ? 0 : i.getRi_cantidad())
						* (i.getRi_precio() == null ? 0d : i.getRi_precio()))
				.sum();
	}


}
