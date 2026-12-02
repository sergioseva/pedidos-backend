package com.librosmario.pedidos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * One line of a sale. The book data is denormalized on purpose, exactly as PedidoItem does it:
 * cg_catalogo is deleted and rebuilt wholesale on every catalog import, so a foreign key would
 * either block the import or erase sale history. precio is the price actually charged, captured
 * at the moment of sale -- a later reprice must not rewrite what the customer paid.
 */
@Entity
@Table(name = "vi_venta_item")
public class VentaItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "vi_venta_item_k")
	private Integer id;

	/** @JsonIgnore breaks the cycle that would otherwise recurse when serializing a Venta. */
	@JsonIgnore
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "vi_venta_ve", updatable = false)
	private Venta venta;

	@Column(name = "vi_cantidad")
	private Integer cantidad;

	@Column(name = "vi_nombre_libro")
	private String libro;

	@Column(name = "vi_autor")
	private String autor;

	@Column(name = "vi_editorial")
	private String editorial;

	@Column(name = "vi_isbn")
	private String isbn;

	@Column(name = "vi_precio")
	private Double precio;

	/**
	 * Cuenta de proveedor a la que pertenece este libro, cuando es de una distribuidora que lo
	 * vende primero y factura despues (vendemos, despues ella nos manda la lista, despues llega la
	 * factura). Null para un libro de stock propio, que no pasa por este circuito.
	 */
	@ManyToOne
	@JoinColumn(name = "vi_cuenta_proveedor_cp")
	private CuentaProveedor cuentaProveedor;

	/**
	 * Porcentaje (0-100) que la libreria se queda de esta venta. Se completa con el default de
	 * {@link #cuentaProveedor} al vender, pero sigue editable hasta que el item se asigna a una
	 * factura real: el mismo proveedor factura distinto segun el libro, y solo se sabe el numero
	 * exacto cuando llega la factura.
	 */
	@Column(name = "vi_margen")
	private Double margenPct;

	/**
	 * Factura de la distribuidora que cubre esta venta. Null mientras esta pendiente de facturar.
	 * Una vez asignada, el item queda fuera de la lista de pendientes -- nunca se borra.
	 */
	@ManyToOne
	@JoinColumn(name = "vi_factura_fa")
	private Factura factura;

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

	public Integer getCantidad() {
		return cantidad;
	}

	public void setCantidad(Integer cantidad) {
		this.cantidad = cantidad;
	}

	public String getLibro() {
		return libro;
	}

	public void setLibro(String libro) {
		this.libro = libro;
	}

	public String getAutor() {
		return autor;
	}

	public void setAutor(String autor) {
		this.autor = autor;
	}

	public String getEditorial() {
		return editorial;
	}

	public void setEditorial(String editorial) {
		this.editorial = editorial;
	}

	public String getIsbn() {
		return isbn;
	}

	public void setIsbn(String isbn) {
		this.isbn = isbn;
	}

	public Double getPrecio() {
		return precio;
	}

	public void setPrecio(Double precio) {
		this.precio = precio;
	}

	public CuentaProveedor getCuentaProveedor() {
		return cuentaProveedor;
	}

	public void setCuentaProveedor(CuentaProveedor cuentaProveedor) {
		this.cuentaProveedor = cuentaProveedor;
	}

	public Double getMargenPct() {
		return margenPct;
	}

	public void setMargenPct(Double margenPct) {
		this.margenPct = margenPct;
	}

	public Factura getFactura() {
		return factura;
	}

	public void setFactura(Factura factura) {
		this.factura = factura;
	}

	/** Lo que la distribuidora le va a facturar por esta linea, con el margen que tenga asignado hoy. */
	public double getMontoAFacturar() {
		double cant = cantidad == null ? 0 : cantidad;
		double prec = precio == null ? 0d : precio;
		return cant * prec - getGanancia();
	}

	/** Lo que la libreria se queda de esta linea: el margen sobre el total vendido. */
	public double getGanancia() {
		double margen = margenPct == null ? 0d : margenPct;
		double cant = cantidad == null ? 0 : cantidad;
		double prec = precio == null ? 0d : precio;
		return cant * prec * margen / 100d;
	}
}
