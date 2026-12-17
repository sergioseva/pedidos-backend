package com.librosmario.pedidos.payload;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import com.librosmario.pedidos.entity.Pedido;

/**
 * Un pedido con seña visto desde la pantalla de venta: lo justo para reconocerlo y elegirlo
 * (quien, cuando, que libros, cuanto dejo), sin arrastrar el pedido entero.
 */
public class PedidoSeniaDTO {

	private final int id;
	private final LocalDateTime fecha;
	private final Integer clienteId;
	private final String cliente;
	private final double senia;
	private final double total;
	private final String medioPago;
	private final String libros;
	private final List<Item> items;

	public PedidoSeniaDTO(Pedido pedido) {
		this.id = pedido.getId();
		this.fecha = pedido.getFecha();
		this.clienteId = pedido.getCliente() == null ? null : pedido.getCliente().getId();
		this.cliente = pedido.getCliente() == null ? "" : pedido.getCliente().getNombre();
		this.senia = pedido.getSenia() == null ? 0d : pedido.getSenia();
		this.total = pedido.getTotal() == null ? 0d : pedido.getTotal();
		this.medioPago = pedido.getMedioPago();
		this.libros = pedido.getPedidoItems() == null ? "" : pedido.getPedidoItems().stream()
				.map(i -> i.getLibro() == null ? "" : i.getLibro().trim())
				.filter(l -> !l.isEmpty())
				.collect(Collectors.joining(", "));
		// Los libros con su precio: la venta que retira el pedido los carga solos, asi lo que se
		// cobra es el total del pedido menos la seña, sin tener que volver a escanearlos.
		this.items = pedido.getPedidoItems() == null ? List.of()
				: pedido.getPedidoItems().stream().map(Item::new).toList();
	}

	public List<Item> getItems() {
		return items;
	}

	public static class Item {
		private final String isbn;
		private final String libro;
		private final String autor;
		private final String editorial;
		private final int cantidad;
		private final double precio;

		Item(com.librosmario.pedidos.entity.PedidoItem item) {
			this.isbn = item.getIsbn();
			this.libro = item.getLibro() == null ? "" : item.getLibro().trim();
			this.autor = item.getAutor();
			this.editorial = item.getEditorial();
			this.cantidad = item.getCantidad() == null ? 1 : item.getCantidad();
			this.precio = item.getPrecio() == null ? 0d : item.getPrecio();
		}

		public String getIsbn() {
			return isbn;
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

		public int getCantidad() {
			return cantidad;
		}

		public double getPrecio() {
			return precio;
		}
	}

	public int getId() {
		return id;
	}

	public LocalDateTime getFecha() {
		return fecha;
	}

	public Integer getClienteId() {
		return clienteId;
	}

	public String getCliente() {
		return cliente;
	}

	public double getSenia() {
		return senia;
	}

	public double getTotal() {
		return total;
	}

	public String getMedioPago() {
		return medioPago;
	}

	public String getLibros() {
		return libros;
	}
}
