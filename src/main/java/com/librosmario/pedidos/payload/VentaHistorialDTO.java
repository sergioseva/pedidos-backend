package com.librosmario.pedidos.payload;

import java.time.LocalDateTime;
import java.util.List;

import com.librosmario.pedidos.entity.Cliente;
import com.librosmario.pedidos.entity.Venta;
import com.librosmario.pedidos.entity.VentaItem;

/**
 * Una venta para quien no es admin (un empleado en el mostrador): que se vendio, a quien, cuando y
 * por cuanto. Deja afuera lo contable de cada item -- cuenta de proveedor, margen, ganancia y
 * factura --, que es lo que hace sensible al listado completo. Los nombres de los campos son los
 * mismos que los de {@link Venta}, asi la pantalla usa el mismo modelo para los dos.
 */
public class VentaHistorialDTO {

	private final Integer id;
	private final LocalDateTime fecha;
	private final Cliente cliente;
	private final Double total;
	private final Double senia;
	private final Integer pedidoId;
	private final String medioPago;
	private final String segundoMedioPago;
	private final Double montoSegundoMedio;
	private final String observaciones;
	/** Descuento en plata sobre el ticket; total ya lo trae restado. */
	private final Double descuento;
	private final String usuario;
	private final List<Item> items;

	public VentaHistorialDTO(Venta venta) {
		this.id = venta.getId();
		this.fecha = venta.getFecha();
		this.cliente = venta.getCliente();
		this.total = venta.getTotal();
		this.descuento = venta.getDescuento();
		this.senia = venta.getSenia();
		this.pedidoId = venta.getPedidoId();
		this.medioPago = venta.getMedioPago();
		this.segundoMedioPago = venta.getSegundoMedioPago();
		this.montoSegundoMedio = venta.getMontoSegundoMedio();
		this.observaciones = venta.getObservaciones();
		this.usuario = venta.getUsuario();
		this.items = venta.getItems().stream().map(Item::new).toList();
	}

	public Integer getId() {
		return id;
	}

	public LocalDateTime getFecha() {
		return fecha;
	}

	public Cliente getCliente() {
		return cliente;
	}

	public Double getDescuento() {
		return descuento;
	}

	public Double getTotal() {
		return total;
	}

	public Double getSenia() {
		return senia;
	}

	public Integer getPedidoId() {
		return pedidoId;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public String getSegundoMedioPago() {
		return segundoMedioPago;
	}

	public Double getMontoSegundoMedio() {
		return montoSegundoMedio;
	}

	public String getObservaciones() {
		return observaciones;
	}

	public String getUsuario() {
		return usuario;
	}

	public List<Item> getItems() {
		return items;
	}

	public static class Item {
		private final Integer id;
		private final Integer cantidad;
		private final String libro;
		private final String autor;
		private final String editorial;
		private final String isbn;
		private final Double precio;

		Item(VentaItem item) {
			this.id = item.getId();
			this.cantidad = item.getCantidad();
			this.libro = item.getLibro();
			this.autor = item.getAutor();
			this.editorial = item.getEditorial();
			this.isbn = item.getIsbn();
			this.precio = item.getPrecio();
		}

		public Integer getId() {
			return id;
		}

		public Integer getCantidad() {
			return cantidad;
		}

		public String getLibro() {
			return libro;
		}

		public String getAutor() {
			return autor;
		}

		public String getEditorial() {
			return editorial;
		}

		public String getIsbn() {
			return isbn;
		}

		public Double getPrecio() {
			return precio;
		}
	}
}
