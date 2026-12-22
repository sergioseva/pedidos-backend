package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.Cliente;
import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.entity.Pedido;
import com.librosmario.pedidos.entity.Venta;
import com.librosmario.pedidos.entity.VentaItem;
import com.librosmario.pedidos.entity.VentaPago;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.payload.VentaPorDiaDTO;
import com.librosmario.pedidos.payload.VentaResumenDTO;
import com.librosmario.pedidos.repository.ClienteRepository;
import com.librosmario.pedidos.repository.CuentaProveedorRepository;
import com.librosmario.pedidos.repository.PedidoRepository;
import com.librosmario.pedidos.repository.VentaItemRepository;
import com.librosmario.pedidos.repository.VentaRepository;
import com.librosmario.pedidos.repository.specifications.VentaSpecifications;

@Service
public class VentaService {

	private static final Logger logger = LogManager.getLogger(VentaService.class);

	/** Reports default to the last month rather than scanning all history. */
	private static final int DIAS_POR_DEFECTO = 30;

	@Autowired
	VentaRepository repository;

	@Autowired
	ClienteRepository clienteRepository;

	@Autowired
	CuentaProveedorRepository cuentaProveedorRepository;

	@Autowired
	VentaItemRepository ventaItemRepository;

	@Autowired
	PedidoRepository pedidoRepository;

	/**
	 * Records a sale. Everything about the money is decided here, not by the caller: the total is
	 * recomputed from the lines, the timestamp comes from the server clock, and the operator is
	 * taken from the authenticated principal. A till record that trusted the browser would be
	 * worthless as an accountability record.
	 */
	@Transactional
	public Venta createVenta(Venta venta) {
		if (venta.getItems() == null || venta.getItems().isEmpty()) {
			throw new BadRequestException("La venta debe tener al menos un item");
		}
		if (venta.getMedioPago() == null || !MedioPago.VALORES.contains(venta.getMedioPago())) {
			throw new BadRequestException("Medio de pago invalido: " + venta.getMedioPago());
		}

		venta.setCliente(resolverCliente(venta.getCliente()));

		double total = 0d;
		for (VentaItem item : venta.getItems()) {
			validarItem(item);
			item.setVenta(venta);
			// A client-supplied id could otherwise re-point an existing line at this sale.
			item.setId(null);
			item.setFactura(null);
			resolverCuentaProveedor(item);
			total += item.getCantidad() * item.getPrecio();
		}

		venta.setTotal(redondear(total - aplicarDescuento(venta, redondear(total))));
		aplicarSeniaDelPedido(venta);
		validarOtrosPagos(venta);
		venta.setFecha(LocalDateTime.now());
		venta.setUsuario(usuarioActual());

		Venta guardada = repository.save(venta);
		logger.info("Venta {} registrada por '{}': {} items, total {}",
				guardada.getId(), guardada.getUsuario(), guardada.getItems().size(), guardada.getTotal());
		return guardada;
	}

	/**
	 * Descuento en plata sobre el ticket: redondeado al centavo, no negativo y no mas que lo que
	 * suman las lineas. Devuelve cuanto se descuenta (0 sin descuento) y lo deja en la venta.
	 */
	private double aplicarDescuento(Venta venta, double subtotal) {
		Double descuento = venta.getDescuento();
		if (descuento == null || descuento == 0d) {
			venta.setDescuento(null);
			return 0d;
		}
		double redondeado = redondear(descuento);
		if (redondeado < 0d) {
			throw new BadRequestException("El descuento no puede ser negativo");
		}
		if (redondeado > subtotal) {
			throw new BadRequestException("El descuento ($" + redondeado
					+ ") es mayor que el total de la venta ($" + subtotal + ")");
		}
		venta.setDescuento(redondeado);
		return redondeado;
	}

	/**
	 * Pago con varios medios: ninguno se repite, cada uno lleva su monto (tambien el principal) y
	 * entre todos suman exactamente lo que se cobra. Si no suma, se rechaza: completar la diferencia
	 * con el principal registraba como cobrada plata que el cliente no habia pagado.
	 */
	private void validarOtrosPagos(Venta venta) {
		pasarSegundoMedioAOtrosPagos(venta);
		Set<String> usados = new HashSet<>();
		usados.add(venta.getMedioPago());
		double suma = 0d;
		for (VentaPago pago : venta.getOtrosPagos()) {
			if (pago == null || pago.getMedioPago() == null || !MedioPago.VALORES.contains(pago.getMedioPago())) {
				throw new BadRequestException("Medio de pago invalido: " + (pago == null ? null : pago.getMedioPago()));
			}
			if (!usados.add(pago.getMedioPago())) {
				throw new BadRequestException("Los medios de pago tienen que ser distintos: se repite "
						+ pago.getMedioPago());
			}
			double monto = redondear(pago.getMonto() == null ? 0d : pago.getMonto());
			if (monto <= 0) {
				throw new BadRequestException("Falta cuanto se paga con " + pago.getMedioPago());
			}
			// Igual que en los items: un id del navegador podria apuntar al pago de otra venta.
			pago.setId(null);
			pago.setVenta(venta);
			pago.setMonto(monto);
			suma += monto;
		}
		if (venta.getOtrosPagos().isEmpty()) {
			return;
		}
		double principal = redondear(venta.getMontoPrincipal() == null ? 0d : venta.getMontoPrincipal());
		if (principal <= 0) {
			throw new BadRequestException("Falta cuanto se paga con " + venta.getMedioPago());
		}
		double pagado = redondear(suma + principal);
		double cobrado = redondear(venta.getCobrado());
		if (pagado != cobrado) {
			throw new BadRequestException("Los medios de pago suman $" + pagado + " y hay que cobrar $" + cobrado);
		}
	}

	/** Compatibilidad con la pantalla anterior a V35 (ver Venta.segundoMedioPago). */
	private void pasarSegundoMedioAOtrosPagos(Venta venta) {
		if (venta.getOtrosPagos().isEmpty() && venta.getSegundoMedioPago() != null
				&& !venta.getSegundoMedioPago().isBlank()) {
			venta.getOtrosPagos().add(new VentaPago(venta.getSegundoMedioPago(), venta.getMontoSegundoMedio()));
			// Esa pantalla no mandaba el monto del principal: le mostraba el resto al operador.
			venta.setMontoPrincipal(venta.getCobrado()
					- (venta.getMontoSegundoMedio() == null ? 0d : venta.getMontoSegundoMedio()));
		}
	}

	/**
	 * Si la venta retira un pedido señado, descuenta esa seña: ya entro a Caja el dia del pedido, y
	 * lo que el cliente paga ahora es solo el resto. El monto se copia del pedido aca, no lo manda el
	 * navegador. Un pedido se retira una sola vez (tambien lo cierra uk_ve_pedido en la base).
	 */
	private void aplicarSeniaDelPedido(Venta venta) {
		venta.setSenia(null);
		if (venta.getPedidoId() == null) {
			return;
		}
		Pedido pedido = pedidoRepository.findById(venta.getPedidoId())
				.orElseThrow(() -> new ResourceNotFoundException("Pedido", "id", venta.getPedidoId()));
		if (repository.existsByPedidoId(pedido.getId())) {
			throw new BadRequestException("El pedido #" + pedido.getId() + " ya se retiro con otra venta");
		}
		double senia = redondear(pedido.getSenia() == null ? 0d : pedido.getSenia());
		if (senia > venta.getTotal()) {
			throw new BadRequestException("La seña del pedido #" + pedido.getId() + " ($" + senia
					+ ") es mayor que el total de la venta ($" + venta.getTotal() + ")");
		}
		venta.setSenia(senia);
		if (venta.getCliente() == null) {
			venta.setCliente(pedido.getCliente());
		}
	}

	/**
	 * Cliente is optional. An empty or id-less object from the form is treated as "no cliente"
	 * rather than persisted as a junk row; a real id must resolve to a real customer.
	 */
	private Cliente resolverCliente(Cliente cliente) {
		// Cliente.id is a primitive int, so an empty {} from the form arrives as id=0, not null.
		if (cliente == null || cliente.getId() <= 0) {
			return null;
		}
		return clienteRepository.findById(cliente.getId())
				.orElseThrow(() -> new ResourceNotFoundException("Cliente", "id", cliente.getId()));
	}

	/**
	 * Un item puede venir marcado con la cuenta de proveedor del libro que vendio (el proveedor
	 * lo vende primero y lo factura despues). Si no trae margen propio, se completa con el
	 * default de esa cuenta: el operador lo ve y lo puede cambiar antes de confirmar, y mas
	 * adelante, cuando llegue la factura real, se puede corregir otra vez.
	 */
	private void resolverCuentaProveedor(VentaItem item) {
		if (item.getCuentaProveedor() == null || item.getCuentaProveedor().getId() == null) {
			item.setCuentaProveedor(null);
			return;
		}
		CuentaProveedor managed = cuentaProveedorRepository.findById(item.getCuentaProveedor().getId())
				.orElseThrow(() -> new ResourceNotFoundException("CuentaProveedor", "id",
						item.getCuentaProveedor().getId()));
		item.setCuentaProveedor(managed);
		if (item.getMargenPct() == null) {
			item.setMargenPct(managed.getMargen());
		}
	}

	/**
	 * Corrige la cuenta de proveedor de un item ya vendido, y de paso el margen: la venta en si
	 * no se puede editar (es evidencia de lo que se cobro), pero esta es metadata de contabilidad
	 * que se carga aparte y se puede haber marcado mal al vender. Si margenPct viene null se
	 * recalcula al default de la cuenta nueva -- el de la anterior no tiene por que aplicarle --
	 * pero el operador lo puede pisar con un valor propio en el mismo llamado, o corregirlo mas
	 * adelante sin tocar la cuenta (mandando la misma cuentaProveedorId que ya tenia).
	 *
	 * Una vez que el item ya se asigno a una factura, queda fijo: cambiarle la cuenta o el margen
	 * despues dejaria esa factura con un numero que no es el que se asigno.
	 */
	@Transactional
	public void actualizarCuentaProveedor(Integer ventaItemId, Integer cuentaProveedorId, Double margenPct) {
		VentaItem item = ventaItemRepository.findById(ventaItemId)
				.orElseThrow(() -> new ResourceNotFoundException("VentaItem", "id", ventaItemId));
		if (item.getFactura() != null) {
			throw new BadRequestException("El item ya fue asignado a una factura, no se puede cambiar el proveedor");
		}
		if (margenPct != null && (margenPct < 0 || margenPct > 100)) {
			throw new BadRequestException("Margen invalido: " + margenPct);
		}
		if (cuentaProveedorId == null) {
			item.setCuentaProveedor(null);
			item.setMargenPct(null);
		} else {
			CuentaProveedor cuenta = cuentaProveedorRepository.findById(cuentaProveedorId)
					.orElseThrow(() -> new ResourceNotFoundException("CuentaProveedor", "id", cuentaProveedorId));
			item.setCuentaProveedor(cuenta);
			item.setMargenPct(margenPct != null ? margenPct : cuenta.getMargen());
		}
		ventaItemRepository.save(item);
		logger.info("VentaItem '{}' cambiado a cuenta de proveedor '{}', margen '{}'",
				ventaItemId, cuentaProveedorId, item.getMargenPct());
	}

	private void validarItem(VentaItem item) {
		if (item.getCantidad() == null || item.getCantidad() <= 0) {
			throw new BadRequestException("Cantidad invalida para '" + item.getLibro() + "'");
		}
		if (item.getPrecio() == null || item.getPrecio() < 0) {
			throw new BadRequestException("Precio invalido para '" + item.getLibro() + "'");
		}
		if (item.getLibro() == null || item.getLibro().trim().isEmpty()) {
			throw new BadRequestException("El item debe tener un libro");
		}
	}

	/** Bounds the drift of Double arithmetic at the boundary. See VentaController for the debt note. */
	private double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}

	private String usuarioActual() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		return auth == null ? null : auth.getName();
	}

	public Venta findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Venta", "id", id));
	}

	/** Mas nueva primero: es lo que importa ver de entrada en un listado de ventas. */
	private static final Sort ORDEN_MAS_NUEVA_PRIMERO = Sort.by(Sort.Direction.DESC, "fecha");

	public List<Venta> findByAll(String libro, String cliente, String isbn, String fechaDesde, String fechaHasta) {
		Specification<Venta> specification = Specification
				.where(libro == null || libro.isEmpty() ? null : VentaSpecifications.itemLibroContains(libro))
				.and(cliente == null || cliente.isEmpty() ? null : VentaSpecifications.clienteContains(cliente))
				.and(isbn == null || isbn.isEmpty() ? null : VentaSpecifications.itemIsbnEquals(isbn));
		specification = addDates(specification, fechaDesde, fechaHasta);
		return repository.findAll(specification, ORDEN_MAS_NUEVA_PRIMERO);
	}

	public List<Venta> findByAny(String expression, String fechaDesde, String fechaHasta) {
		Specification<Venta> specification = null;
		if (expression != null && !expression.isEmpty()) {
			specification = Specification.where(VentaSpecifications.itemLibroContains(expression))
					.or(VentaSpecifications.clienteContains(expression))
					.or(VentaSpecifications.observacionesContains(expression))
					.or(VentaSpecifications.itemIsbnEquals(expression));
		}
		specification = addDates(specification == null ? Specification.where(null) : specification,
				fechaDesde, fechaHasta);
		return repository.findAll(specification, ORDEN_MAS_NUEVA_PRIMERO);
	}

	/**
	 * The ticket-level report as a .xlsx, for the same filter the consulta screen is showing (search
	 * term + date range) so the file matches what the admin is looking at. Ordered by date.
	 */
	public byte[] generarReporte(String parametro, String fechaDesde, String fechaHasta) {
		List<Venta> ventas = findByAny(parametro, fechaDesde, fechaHasta);
		ventas.sort(Comparator.comparing(Venta::getFecha,
				Comparator.nullsLast(Comparator.naturalOrder())));
		return VentaReporteExcel.build(ventas);
	}

	/**
	 * Las lineas no saben del descuento del ticket: se resta aparte, por dia, para que el total
	 * de cada dia sea lo vendido de verdad (lo mismo que suma resumen() desde ve_total).
	 */
	public List<VentaPorDiaDTO> ventasPorDia(String fechaDesde, String fechaHasta) {
		LocalDateTime desde = desde(fechaDesde);
		LocalDateTime hasta = hasta(fechaHasta);
		java.util.Map<java.time.LocalDate, Double> descuentos = new java.util.HashMap<>();
		for (Object[] fila : repository.descuentosPorDia(desde, hasta)) {
			descuentos.put(java.time.LocalDate.of(((Number) fila[0]).intValue(), ((Number) fila[1]).intValue(),
					((Number) fila[2]).intValue()), ((Number) fila[3]).doubleValue());
		}
		return repository.ventasPorDia(desde, hasta).stream()
				.map(d -> d.menos(descuentos.getOrDefault(d.getFecha(), 0d)))
				.toList();
	}

	public VentaResumenDTO resumen(String fechaDesde, String fechaHasta) {
		LocalDateTime desde = desde(fechaDesde);
		LocalDateTime hasta = hasta(fechaHasta);
		long ventas = repository.contarVentas(desde, hasta);
		Double total = repository.totalVendido(desde, hasta);
		Long unidades = repository.unidadesVendidas(desde, hasta);
		return new VentaResumenDTO(ventas, unidades == null ? 0L : unidades,
				redondear(total == null ? 0d : total));
	}

	@Transactional
	public void deleteVenta(Integer id) {
		Venta venta = findById(id);
		logger.warn("Venta {} (total {}) eliminada", venta.getId(), venta.getTotal());
		repository.delete(venta);
	}

	private Specification<Venta> addDates(Specification<Venta> specification, String fechaDesde, String fechaHasta) {
		if (fechaDesde != null && !fechaDesde.isEmpty()) {
			specification = specification.and(VentaSpecifications.fechaGreaterOrEquals(desde(fechaDesde)));
		}
		if (fechaHasta != null && !fechaHasta.isEmpty()) {
			specification = specification.and(VentaSpecifications.fechaLessOrEquals(hasta(fechaHasta)));
		}
		return specification;
	}

	private LocalDateTime desde(String fecha) {
		if (fecha == null || fecha.isEmpty()) {
			return LocalDate.now().minusDays(DIAS_POR_DEFECTO).atStartOfDay();
		}
		return parse(fecha).atStartOfDay();
	}

	/** End of day, so "hasta=2026-07-16" includes everything sold on the 16th. */
	private LocalDateTime hasta(String fecha) {
		if (fecha == null || fecha.isEmpty()) {
			return LocalDate.now().atTime(LocalTime.MAX);
		}
		return parse(fecha).atTime(LocalTime.MAX);
	}

	private LocalDate parse(String fecha) {
		try {
			return LocalDate.parse(fecha);
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: '" + fecha + "'. Formato esperado yyyy-MM-dd");
		}
	}
}
