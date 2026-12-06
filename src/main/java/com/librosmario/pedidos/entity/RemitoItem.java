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

import com.fasterxml.jackson.annotation.JsonIgnore;

@Entity
@Table(name="ri_remito_item")
public class RemitoItem {
	
	 @Id
	 @GeneratedValue(strategy=GenerationType.IDENTITY)
	 @Column(name="ri_remito_item_k")
	 private Integer ri_remito_item_k;
	 
	 @JsonIgnore
	 @ManyToOne(cascade= {CascadeType.PERSIST, CascadeType.MERGE,
			 CascadeType.DETACH, CascadeType.REFRESH})
	 @JoinColumn(name="ri_remito_re")
	 private Remito ri_remito_re;
	 
	 @JsonIgnore
	 @ManyToOne(cascade= {CascadeType.PERSIST, CascadeType.MERGE,
			 CascadeType.DETACH, CascadeType.REFRESH})
	 @JoinColumn(name="ri_catalogo_cg")
	 private Catalogo ri_catalogo_cg;
	 
	 @Column(name="ri_cantidad")
	 private Integer ri_cantidad;
	 
	 @Column(name="ri_nombre_libro")
	 private String ri_nombre_libro;
	 
	 @Column(name="ri_autor")
	 private String ri_autor;
	 
	 @Column(name="ri_editorial")
	 private String ri_editorial;
	 
	 @Column(name="ri_isbn")
	 private String ri_isbn;
	 
	 @Column(name="ri_precio")
	 private Double ri_precio;

	 /**
	  * Precio vigente, cuando se actualizo despues de la entrega. Va aparte de ri_precio para no
	  * reescribir un remito ya emitido: la entrega reimpresa tiene que seguir diciendo con que
	  * precio se entrego. El saldo y la liquidacion usan este si esta cargado.
	  */
	 @Column(name="ri_precio_actual")
	 private Double ri_precio_actual;
	 
	 @Column(name="ri_factura")
	 private String ri_factura;

	 @Column(name="ri_motivo")
	 private String ri_motivo;

	 /**
	  * Cuenta de proveedor a la que pertenece este libro, cuando la libreria lo tiene en
	  * consignacion de un distribuidor y a su vez lo consigna a un comercio -- mismo circuito que
	  * VentaItem.cuentaProveedor, pero la venta la hizo el comercio, no el mostrador. Se elige al
	  * entregar (remito de tipo CONSIGNACION); null para un libro de stock propio, que no pasa por
	  * este circuito. Solo importa en el remito de venta (VENTA_CONSIGNACION) generado al
	  * liquidar: ese es el que entra en Pendientes de Facturar.
	  */
	 @ManyToOne
	 @JoinColumn(name="ri_cuenta_proveedor_cp")
	 private CuentaProveedor cuentaProveedor;

	 /** Mismo sentido que VentaItem.margenPct: editable hasta que el item se asigna a una factura real. */
	 @Column(name="ri_margen")
	 private Double margenPct;

	 /**
	  * Factura de la distribuidora que cubre esta venta en consignacion. Null mientras esta
	  * pendiente de facturar; una vez asignada, el item queda fuera de Pendientes de Facturar.
	  */
	 @ManyToOne
	 @JoinColumn(name="ri_factura_fa")
	 private Factura factura;


	public Integer getRi_remito_item_k() {
		return ri_remito_item_k;
	}
	public void setRi_remito_item_k(Integer ri_remito_item_k) {
		this.ri_remito_item_k = ri_remito_item_k;
	}
	public Remito getRi_remito_re() {
		return ri_remito_re;
	}
	public void setRi_remito_re(Remito ri_remito_re) {
		this.ri_remito_re = ri_remito_re;
	}
	public Catalogo getRi_catalogo_cg() {
		return ri_catalogo_cg;
	}
	public void setRi_catalogo_cg(Catalogo ri_catalogo_cg) {
		this.ri_catalogo_cg = ri_catalogo_cg;
	}
	public Integer getRi_cantidad() {
		return ri_cantidad;
	}
	public void setRi_cantidad(Integer ri_cantidad) {
		this.ri_cantidad = ri_cantidad;
	}
	public String getRi_nombre_libro() {
		return ri_nombre_libro;
	}
	public void setRi_nombre_libro(String ri_nombre_libro) {
		this.ri_nombre_libro = ri_nombre_libro;
	}
	public String getRi_autor() {
		return ri_autor;
	}
	public void setRi_autor(String ri_autor) {
		this.ri_autor = ri_autor;
	}
	public String getRi_editorial() {
		return ri_editorial;
	}
	public void setRi_editorial(String ri_editorial) {
		this.ri_editorial = ri_editorial;
	}
	public String getRi_isbn() {
		return ri_isbn;
	}
	public void setRi_isbn(String ri_isbn) {
		this.ri_isbn = ri_isbn;
	}
	public Double getRi_precio() {
		return ri_precio;
	}
	public void setRi_precio(Double ri_precio) {
		this.ri_precio = ri_precio;
	}
	public Double getRi_precio_actual() {
		return ri_precio_actual;
	}
	public void setRi_precio_actual(Double ri_precio_actual) {
		this.ri_precio_actual = ri_precio_actual;
	}

	/** El vigente si se actualizo, y si no el de la entrega. */
	public Double getPrecioVigente() {
		return ri_precio_actual != null ? ri_precio_actual : ri_precio;
	}

	public String getRi_factura() {
		return ri_factura;
	}
	public void setRi_factura(String ri_factura) {
		this.ri_factura = ri_factura;
	}
	public String getRi_motivo() {
		return ri_motivo;
	}
	public void setRi_motivo(String ri_motivo) {
		this.ri_motivo = ri_motivo;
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
		double cant = ri_cantidad == null ? 0 : ri_cantidad;
		double prec = getPrecioVigente() == null ? 0d : getPrecioVigente();
		double margen = margenPct == null ? 0d : margenPct;
		return cant * prec - (cant * prec * margen / 100d);
	}

}
