package com.librosmario.pedidos.payload;

import java.time.LocalDateTime;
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
