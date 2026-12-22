package com.librosmario.pedidos.entity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.hibernate.annotations.BatchSize;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A counter sale: one ticket, many lines. Independent of Pedido -- an order is a special request
 * for a book the shop does not have, a Venta is a book leaving the shelf right now.
 *
 * fecha, total and usuario are all set by the server in VentaService and ignored on input: this
 * record exists to be accountable, so nothing about the money may come from the browser.
 */
@Entity
@Table(name = "ve_venta", indexes = @Index(name = "ix_ve_fecha", columnList = "ve_fecha"))
public class Venta {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "ve_venta_k")
	private Integer id;

	/** Optional: most counter sales are anonymous. */
	@ManyToOne
	@JoinColumn(name = "ve_cliente_cl")
	private Cliente cliente;

	@Column(name = "ve_fecha")
	private LocalDateTime fecha;

	/**
	 * Lo que se vendio: la suma de las lineas menos el descuento (ve_descuento). Es lo que suman
	 * Caja, el cierre y los reportes, asi que con esto ya descontado no hay que tocar cada consulta.
	 */
	@Column(name = "ve_total")
	private Double total;

	/** Descuento en plata (no porcentaje) sobre el ticket, V33. null o 0: sin descuento. */
	@Column(name = "ve_descuento")
	private Double descuento;

	@Column(name = "ve_observaciones")
	private String observaciones;

	/** Uno de {@link MedioPago#VALORES}. Alimenta el resumen de Caja por medio de pago. */
	@Column(name = "ve_medio_pago", length = 40)
	private String medioPago;

	/**
	 * Los otros medios con los que se pago, cada uno con su parte (V35). El medio principal se queda
	 * con el resto de lo cobrado (total - seña - la suma de estas partes). Vacia en una venta pagada
	 * por un solo medio. BatchSize: el detalle de Caja y el historial la leen venta por venta.
	 */
	@OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	@BatchSize(size = 100)
	private List<VentaPago> otrosPagos = new ArrayList<>();

	/**
	 * Solo de entrada: cuanto se paga con el medio principal cuando hay otros. No se guarda (es el
	 * resto de lo cobrado), pero se exige para comprobar que lo cargado suma lo que se cobra: sin
	 * esto, lo que faltara iba a parar al principal sin que nadie lo hubiera confirmado.
	 */
	@Transient
	@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
	private Double montoPrincipal;

	/**
	 * Solo de entrada: como mandaba el pago dividido la pantalla anterior a V35. Una pestaña abierta
	 * desde antes de actualizar lo sigue mandando asi, e ignorarlo anotaria todo en el medio
	 * principal sin avisar. VentaService lo pasa a {@link #otrosPagos}.
	 */
	@Transient
	@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
	private String segundoMedioPago;

	@Transient
	@JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
	private Double montoSegundoMedio;

	/**
	 * Who rang the sale up, denormalized so it survives the user being deleted. Not surfaced in the
	 * UI yet, but recorded from the start: it costs nothing now and cannot be reconstructed later.
	 */
	@Column(name = "ve_usuario")
	private String usuario;

	@OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<VentaItem> items = new ArrayList<>();

	/**
	 * El pedido que el cliente retira con esta venta, si habia dejado seña. Un id suelto y no una
	 * relacion: la venta no necesita el pedido entero, y serializarlo arrastraria sus items y su
	 * cliente en cada listado de ventas.
	 */
	@Column(name = "ve_pedido_pe")
	private Integer pedidoId;

	/**
	 * La seña de ese pedido, que ya entro a Caja el dia del pedido. {@link #total} sigue siendo el
	 * ticket completo (lo vendido); lo que entra a Caja con la venta es total - senia. La pone el
	 * servidor copiandola del pedido al vender, nunca el navegador.
	 */
	@Column(name = "ve_senia")
	private Double senia;

	public Integer getId() {
		return id;
	}

	public void setId(Integer id) {
		this.id = id;
	}

	public Cliente getCliente() {
		return cliente;
	}

	public void setCliente(Cliente cliente) {
		this.cliente = cliente;
	}

	public LocalDateTime getFecha() {
		return fecha;
	}

	public void setFecha(LocalDateTime fecha) {
		this.fecha = fecha;
	}

	public Integer getPedidoId() {
		return pedidoId;
	}

	public void setPedidoId(Integer pedidoId) {
		this.pedidoId = pedidoId;
	}

	public Double getSenia() {
		return senia;
	}

	public void setSenia(Double senia) {
		this.senia = senia;
	}

	public Double getTotal() {
		return total;
	}

	public void setTotal(Double total) {
		this.total = total;
	}

	public String getObservaciones() {
		return observaciones;
	}

	public void setObservaciones(String observaciones) {
		this.observaciones = observaciones;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public void setMedioPago(String medioPago) {
		this.medioPago = medioPago;
	}

	public List<VentaPago> getOtrosPagos() {
		return otrosPagos;
	}

	public void setOtrosPagos(List<VentaPago> otrosPagos) {
		this.otrosPagos = otrosPagos == null ? new ArrayList<>() : otrosPagos;
	}

	public Double getMontoPrincipal() {
		return montoPrincipal;
	}

	public void setMontoPrincipal(Double montoPrincipal) {
		this.montoPrincipal = montoPrincipal;
	}

	public String getSegundoMedioPago() {
		return segundoMedioPago;
	}

	public void setSegundoMedioPago(String segundoMedioPago) {
		this.segundoMedioPago = segundoMedioPago;
	}

	public Double getMontoSegundoMedio() {
		return montoSegundoMedio;
	}

	public void setMontoSegundoMedio(Double montoSegundoMedio) {
		this.montoSegundoMedio = montoSegundoMedio;
	}

	public Double getDescuento() {
		return descuento;
	}

	public void setDescuento(Double descuento) {
		this.descuento = descuento;
	}

	/** Lo cobrado al registrar la venta, sin la seña que ya entro con el pedido. */
	@com.fasterxml.jackson.annotation.JsonIgnore
	public double getCobrado() {
		return (total == null ? 0 : total) - (senia == null ? 0 : senia);
	}

	/** Lo que entro por el medio principal: lo cobrado menos la parte de los otros medios. */
	@com.fasterxml.jackson.annotation.JsonIgnore
	public double getMontoMedioPrincipal() {
		double otros = otrosPagos.stream().mapToDouble(p -> p.getMonto() == null ? 0 : p.getMonto()).sum();
		return Math.round((getCobrado() - otros) * 100) / 100d;
	}

	public String getUsuario() {
		return usuario;
	}

	public void setUsuario(String usuario) {
		this.usuario = usuario;
	}

	public List<VentaItem> getItems() {
		return items;
	}

	public void setItems(List<VentaItem> items) {
		this.items = items;
	}
}
