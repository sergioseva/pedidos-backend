package com.librosmario.pedidos.payload;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.entity.RemitoItem;

/**
 * Una venta en consignacion (un remito VENTA_CONSIGNACION) vista como una venta mas en Consulta
 * de Ventas. No es una Venta: la vendio un comercio y la plata entra cuando el comercio paga
 * (Recibo), asi que no suma en los totales de mostrador ni en Caja por este lado.
 *
 * Sin `contable`, van sin cuenta de proveedor, margen ni factura, igual que VentaHistorialDTO.
 */
public class VentaConsignacionDTO {

	private final Integer remitoId;
	private final Date fecha;
	private final String comercio;
	private final boolean pagado;
	/** Lo que el comercio ya pago: con pagos parciales, puede haber algo cobrado sin estar pago. */
	private final double cobrado;
	/**
	 * La comision del comercio congelada en el remito (0-100). Lo que se le cobra es el total menos
	 * eso (getNeto): el total solo, de tapa, se leia como si hubiera entrado entero a Caja.
	 */
	private final double comision;
	/** Descuento en plata hecho al liquidar, restado del neto. */
	private final double descuento;
	private final List<Item> items = new ArrayList<>();
	private double total;

	public VentaConsignacionDTO(RemitoItem primero) {
		this.remitoId = primero.getRi_remito_re().getRe_remito_k();
		this.fecha = primero.getRi_remito_re().getRe_fecha();
		this.comercio = primero.getRi_remito_re().getRe_comercio_cm() == null ? null
				: primero.getRi_remito_re().getRe_comercio_cm().getDescripcion();
		this.pagado = primero.getRi_remito_re().isPagado();
		this.cobrado = primero.getRi_remito_re().getCobrado();
		Double com = primero.getRi_remito_re().getRe_comision();
		this.comision = com == null ? 0d : com;
		Double desc = primero.getRi_remito_re().getRe_descuento();
		this.descuento = desc == null ? 0d : desc;
	}

	public void agregar(RemitoItem item, boolean contable) {
		Item i = new Item(item, contable);
		items.add(i);
		total += i.cantidad * i.precio;
	}

	public Integer getRemitoId() {
		return remitoId;
	}

	public Date getFecha() {
		return fecha;
	}

	public String getComercio() {
		return comercio;
	}

	public boolean isPagado() {
		return pagado;
	}

	public double getCobrado() {
		return cobrado;
	}

	public List<Item> getItems() {
		return items;
	}

	public double getTotal() {
		return Math.round(total * 100d) / 100d;
	}

	public double getComision() {
		return comision;
	}

	public double getDescuento() {
		return descuento;
	}

	/**
	 * Lo que paga el comercio, lo mismo que entra a Caja: el total menos su comision y menos el
	 * descuento en plata, si hubo.
	 */
	public double getNeto() {
		return Math.max(0d, Math.round((total * (100d - comision) - descuento * 100d)) / 100d);
	}

	public static class Item {
		private final Integer id;
		private final String isbn;
		private final String libro;
		private final int cantidad;
		/** El precio vigente (el actualizado si se cambio despues de entregar). */
		private final double precio;
		private final CuentaProveedor cuentaProveedor;
		private final Double margenPct;
		/** Si ya se asigno a una factura: entonces el proveedor queda fijo. */
		private final Boolean facturado;

		Item(RemitoItem item, boolean contable) {
			this.id = item.getRi_remito_item_k();
			this.isbn = item.getRi_isbn();
			this.libro = item.getRi_nombre_libro();
			this.cantidad = item.getRi_cantidad() == null ? 0 : item.getRi_cantidad();
			this.precio = item.getPrecioVigente() == null ? 0d : item.getPrecioVigente();
			this.cuentaProveedor = contable ? item.getCuentaProveedor() : null;
			this.margenPct = contable ? item.getMargenPct() : null;
			this.facturado = contable ? item.getFactura() != null : null;
		}

		public Integer getId() {
			return id;
		}

		public String getIsbn() {
			return isbn;
		}

		public String getLibro() {
			return libro;
		}

		public int getCantidad() {
			return cantidad;
		}

		public double getPrecio() {
			return precio;
		}

		public CuentaProveedor getCuentaProveedor() {
			return cuentaProveedor;
		}

		public Double getMargenPct() {
			return margenPct;
		}

		public Boolean getFacturado() {
			return facturado;
		}
	}
}
