package com.librosmario.pedidos.service;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.entity.Factura;
import com.librosmario.pedidos.entity.Gasto;
import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.entity.RemitoItem;
import com.librosmario.pedidos.entity.VentaItem;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.payload.AsignarFacturaDTO;
import com.librosmario.pedidos.payload.FacturaRequestDTO;
import com.librosmario.pedidos.payload.FacturaUpdateDTO;
import com.librosmario.pedidos.payload.PendienteFacturarDTO;
import com.librosmario.pedidos.repository.CuentaProveedorRepository;
import com.librosmario.pedidos.repository.FacturaRepository;
import com.librosmario.pedidos.repository.GastoRepository;
import com.librosmario.pedidos.repository.RemitoItemRepository;
import com.librosmario.pedidos.repository.VentaItemRepository;

@Service
public class FacturaService {

	private static final Logger logger = LogManager.getLogger(FacturaService.class);

	@Autowired
	FacturaRepository repository;

	@Autowired
	CuentaProveedorRepository cuentaProveedorRepository;

	@Autowired
	VentaItemRepository ventaItemRepository;

	@Autowired
	RemitoItemRepository remitoItemRepository;

	@Autowired
	GastoRepository gastoRepository;

	/** Margen para comparar montos en pesos con centavos que vienen de sumas de Double. */
	private static final double TOLERANCIA = 0.005;

	@Transactional(readOnly = true)
	public List<Factura> buscar(String tipo, Integer cuentaProveedorId, Integer distribuidoraId) {
		return completarMontoAsignado(completarNotasCredito(repository.buscar(tipo, cuentaProveedorId, distribuidoraId)));
	}

	@Transactional(readOnly = true)
	public Factura findById(Integer id) {
		return completarMontoAsignado(completarNotasCredito(List.of(buscarPorId(id)))).get(0);
	}

	private Factura buscarPorId(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Factura", "id", id));
	}

	/**
	 * Completa lo que no se guarda: en cada factura, cuanto le descuentan sus notas de credito; en
	 * cada nota aplicada, el numero de su factura y si ya se pago. Dos consultas para toda la
	 * lista, no una por fila: las notas pueden no estar en la lista (filtrada por tipo, por
	 * ejemplo) y la factura de una nota tampoco.
	 */
	List<Factura> completarNotasCredito(List<Factura> facturas) {
		List<Integer> ids = facturas.stream().filter(f -> !f.isNotaCredito()).map(Factura::getId).toList();
		Map<Integer, Double> descuentos = new HashMap<>();
		if (!ids.isEmpty()) {
			for (Factura nc : repository.notasCreditoAplicadasA(ids)) {
				descuentos.merge(nc.getAplicadaAFacturaId(), nc.getMonto() == null ? 0 : nc.getMonto(), Double::sum);
			}
		}
		List<Integer> aplicadasA = facturas.stream().filter(f -> f.isNotaCredito() && f.getAplicadaAFacturaId() != null)
				.map(Factura::getAplicadaAFacturaId).distinct().toList();
		Map<Integer, Factura> destinos = new HashMap<>();
		if (!aplicadasA.isEmpty()) {
			repository.findAllById(aplicadasA).forEach(f -> destinos.put(f.getId(), f));
		}
		for (Factura factura : facturas) {
			if (factura.isNotaCredito()) {
				Factura destino = factura.getAplicadaAFacturaId() == null ? null : destinos.get(factura.getAplicadaAFacturaId());
				if (destino != null) {
					factura.setAplicadaAFacturaNumero(destino.getNumero());
					factura.setAplicadaAFacturaPagada(destino.isPagada());
				}
			} else {
				factura.setDescuentoNotasCredito(redondear(descuentos.getOrDefault(factura.getId(), 0.0)));
			}
		}
		return facturas;
	}

	/**
	 * Completa cuanto suman los libros que cada factura ya tiene asignados: una factura se puede
	 * asignar en mas de una tanda, y Pendientes de Facturar necesita saber cuanto falta de verdad.
	 */
	private List<Factura> completarMontoAsignado(List<Factura> facturas) {
		List<Integer> ids = facturas.stream().filter(f -> !f.isNotaCredito()).map(Factura::getId).toList();
		if (ids.isEmpty()) {
			return facturas;
		}
		Map<Integer, Double> asignado = new HashMap<>();
		for (Object[] fila : ventaItemRepository.montoAsignadoPorFactura(ids)) {
			asignado.merge((Integer) fila[0], ((Number) fila[1]).doubleValue(), Double::sum);
		}
		for (Object[] fila : remitoItemRepository.montoAsignadoPorFactura(ids)) {
			asignado.merge((Integer) fila[0], ((Number) fila[1]).doubleValue(), Double::sum);
		}
		facturas.forEach(f -> f.setMontoAsignado(redondear(asignado.getOrDefault(f.getId(), 0.0))));
		return facturas;
	}

	/** Lo que suman las notas de credito aplicadas a una factura, sin contar la que se excluye. */
	private double descuentoDe(Integer facturaId, Integer excluirNotaId) {
		return redondear(repository.notasCreditoAplicadasA(List.of(facturaId)).stream()
				.filter(nc -> !nc.getId().equals(excluirNotaId))
				.mapToDouble(nc -> nc.getMonto() == null ? 0 : nc.getMonto()).sum());
	}

	private static double redondear(double valor) {
		return Math.round(valor * 100) / 100.0;
	}

	/**
	 * Siempre con una cuentaProveedorId, sea el tipo que sea: la misma cuenta puede facturar de
	 * consignacion o de compra en firme segun la factura, nunca es una propiedad fija de la cuenta.
	 */
	public Factura create(FacturaRequestDTO dto) {
		if (dto.getTipo() == null || !Factura.TIPOS.contains(dto.getTipo())) {
			throw new BadRequestException("Tipo de factura invalido: " + dto.getTipo());
		}
		if (dto.getCuentaProveedorId() == null) {
			throw new BadRequestException("Falta la cuenta de proveedor");
		}
		if (dto.getNumero() == null || dto.getNumero().trim().isEmpty()) {
			throw new BadRequestException("Falta el numero de factura");
		}
		if (dto.getMonto() == null || dto.getMonto() <= 0) {
			throw new BadRequestException("El monto tiene que ser mayor a cero");
		}
		CuentaProveedor cuentaProveedor = cuentaProveedorRepository.findById(dto.getCuentaProveedorId())
				.orElseThrow(() -> new ResourceNotFoundException("CuentaProveedor", "id", dto.getCuentaProveedorId()));

		Factura factura = new Factura();
		factura.setTipo(dto.getTipo());
		factura.setCuentaProveedor(cuentaProveedor);
		factura.setNumero(dto.getNumero().trim());
		factura.setFecha(parseFecha(dto.getFecha()));
		factura.setVencimiento(parseFecha(dto.getVencimiento()));
		factura.setMonto(dto.getMonto());
		factura.setNotaCredito(Boolean.TRUE.equals(dto.getNotaCredito()));
		// Aplicada solo con una factura elegida (ver aplicarNotaCredito), nunca como un tilde suelto.
		factura.setAplicada(false);
		factura = repository.save(factura);
		logger.info("Factura '{}' de tipo '{}' creada (notaCredito={})", factura.getId(), factura.getTipo(),
				factura.isNotaCredito());
		return factura;
	}

	/**
	 * Corrige numero, fechas, monto y tipo de una factura que todavia no se pago. El destinatario
	 * (cuentaProveedorId) no se toca aca: es estructural, y cambiarlo despues de cargada dejaria
	 * libros ya asignados apuntando a otra cuenta. El tipo si se puede corregir, salvo que ya
	 * tenga libros asignados -- esos solo tienen sentido si la factura sigue siendo de
	 * consignacion. Una vez pagada la factura queda fija del todo: su monto ya generó un Gasto
	 * real (si es de COMPRA) o ya entra en el cierre de caja por su cuenta (si es de
	 * CONSIGNACION), y cambiar cualquier dato despues dejaria esos numeros desincronizados.
	 */
	@Transactional
	public Factura update(Integer id, FacturaUpdateDTO dto) {
		Factura factura = buscarPorId(id);
		if (factura.isPagada()) {
			throw new BadRequestException("No se puede modificar una factura ya pagada");
		}
		if (dto.getTipo() == null || !Factura.TIPOS.contains(dto.getTipo())) {
			throw new BadRequestException("Tipo de factura invalido: " + dto.getTipo());
		}
		if (!dto.getTipo().equals(factura.getTipo())
				&& (ventaItemRepository.existsByFacturaId(id) || remitoItemRepository.existsByFacturaId(id))) {
			throw new BadRequestException(
					"No se puede cambiar el tipo: ya tiene libros asignados, que solo aplican a consignacion");
		}
		if (dto.getNumero() == null || dto.getNumero().trim().isEmpty()) {
			throw new BadRequestException("Falta el numero de factura");
		}
		if (dto.getMonto() == null || dto.getMonto() <= 0) {
			throw new BadRequestException("El monto tiene que ser mayor a cero");
		}
		if (factura.isNotaCredito() && factura.getAplicadaAFacturaId() != null
				&& Math.abs(dto.getMonto() - nz(factura.getMonto())) > TOLERANCIA) {
			throw new BadRequestException(
					"La nota de credito ya esta aplicada a una factura: quitala de esa factura antes de cambiarle el monto");
		}
		if (!factura.isNotaCredito() && dto.getMonto() < descuentoDe(id, null) - TOLERANCIA) {
			throw new BadRequestException("El monto no puede ser menor que las notas de credito aplicadas a la factura");
		}
		factura.setTipo(dto.getTipo());
		factura.setNumero(dto.getNumero().trim());
		factura.setFecha(parseFecha(dto.getFecha()));
		factura.setVencimiento(parseFecha(dto.getVencimiento()));
		factura.setMonto(dto.getMonto());
		factura = repository.save(factura);
		logger.info("Factura '{}' modificada", factura.getId());
		return completarNotasCredito(List.of(factura)).get(0);
	}

	/**
	 * Una de CONSIGNACION solo se puede borrar sin libros asignados: una vez asignada es un
	 * documento real. Una de COMPRA no tiene libros para asignarle, pero una vez pagada ya generó
	 * un Gasto real -- borrarla la dejaria sin respaldo.
	 */
	@Transactional
	public void delete(Integer id) {
		Factura factura = buscarPorId(id);
		if (ventaItemRepository.existsByFacturaId(id) || remitoItemRepository.existsByFacturaId(id)) {
			throw new BadRequestException("No se puede borrar una factura con libros ya asignados");
		}
		if (factura.isPagada()) {
			throw new BadRequestException("No se puede borrar una factura ya pagada");
		}
		if (factura.isNotaCredito() && factura.getAplicadaAFacturaId() != null
				&& repository.findById(factura.getAplicadaAFacturaId()).map(Factura::isPagada).orElse(false)) {
			throw new BadRequestException("No se puede borrar una nota de credito ya descontada de un pago");
		}
		// Las notas aplicadas a una factura pendiente que se borra quedan libres para otra.
		if (!factura.isNotaCredito()) {
			for (Factura nc : repository.notasCreditoAplicadasA(List.of(id))) {
				nc.setAplicadaAFacturaId(null);
				nc.setAplicada(false);
				repository.save(nc);
			}
		}
		repository.delete(factura);
		logger.info("Factura '{}' borrada", id);
	}

	/**
	 * Registra el pago (con que medio se pago, para el resumen de Caja) y, si es de COMPRA, el
	 * gasto real de mercaderia en el mismo paso: antes de pagarla la factura es solo una deuda, y
	 * recien con el pago sale plata de verdad por un medio en particular. El gasto queda fechado
	 * el dia del pago (no el de la factura) para que el resultado del mes y el cierre de caja lo
	 * reconozcan cuando efectivamente se pagó.
	 *
	 * Una de CONSIGNACION no genera gasto al pagarla: su ganancia ya se reconoce al vender, por
	 * el margen del item (ver ResultadoMensualService), y el pago en si ya se cuenta aparte en el
	 * cierre de caja (FacturaRepository.totalPagadoEnRango). El medio de pago igual se guarda para
	 * las dos: CajaService.resumen lo necesita sin importar el tipo.
	 */
	@Transactional
	public void marcarPagada(Integer id, String fechaPago, String medioPago) {
		Factura factura = buscarPorId(id);
		if (factura.isNotaCredito()) {
			throw new BadRequestException("Una nota de credito no se paga: se aplica a una factura");
		}
		if (factura.isPagada()) {
			throw new BadRequestException("La factura ya esta pagada");
		}
		Date fecha = parseFecha(fechaPago);
		if (fecha == null) {
			throw new BadRequestException("Falta la fecha de pago");
		}
		double aPagar = redondear(nz(factura.getMonto()) - descuentoDe(id, null));
		// Saldada del todo con notas de credito: no sale plata, asi que no hay medio que pedir ni
		// nada que descontar de Caja o registrar como gasto. Queda pagada sin medio.
		boolean saldadaConNotas = aPagar <= TOLERANCIA;
		if (!saldadaConNotas && (medioPago == null || !MedioPago.VALORES.contains(medioPago))) {
			throw new BadRequestException("Medio de pago invalido: " + medioPago);
		}
		factura.setPagada(true);
		factura.setFechaPago(fecha);
		factura.setMedioPago(saldadaConNotas ? null : medioPago);
		repository.save(factura);

		if (Factura.TIPO_COMPRA.equals(factura.getTipo()) && !saldadaConNotas) {
			Gasto gasto = new Gasto();
			gasto.setFecha(fecha);
			gasto.setCategoria(Gasto.CATEGORIA_MERCADERIA);
			// Lo que de verdad se pago: las notas de credito aplicadas bajan el costo de la mercaderia.
			gasto.setMonto(aPagar);
			gasto.setDetalle("Factura " + factura.getNumero() + " - " + descripcionCuenta(factura.getCuentaProveedor()));
			// Sin medio propio a proposito: el pago ya sale de Caja como factura pagada (ver Gasto.facturaId).
			gasto.setFacturaId(factura.getId());
			gastoRepository.save(gasto);
		}
		logger.info("Factura '{}' marcada como pagada", id);
	}

	/**
	 * Descuenta una nota de credito del pago de una factura de la misma cuenta: esa factura sale
	 * de Caja (por su medio) y genera su Gasto por su monto menos sus notas. Vale tambien para una
	 * factura ya pagada -- asi se corrige un pago hecho antes de que existiera esto, en el que la
	 * nota ya se habia descontado en la realidad pero Caja resto el monto completo. En ese caso se
	 * ajusta tambien el Gasto que genero el pago, si es de COMPRA.
	 *
	 * Si la nota ya estaba aplicada a otra factura, se pasa a esta (y esa otra recupera su monto).
	 */
	@Transactional
	public Factura aplicarNotaCredito(Integer notaId, Integer facturaId) {
		Factura nota = buscarPorId(notaId);
		if (!nota.isNotaCredito()) {
			throw new BadRequestException("Solo una nota de credito se puede aplicar a una factura");
		}
		if (facturaId == null) {
			throw new BadRequestException("Falta la factura a la que se aplica");
		}
		Factura factura = buscarPorId(facturaId);
		if (factura.isNotaCredito()) {
			throw new BadRequestException("Una nota de credito se aplica a una factura, no a otra nota de credito");
		}
		if (nota.getCuentaProveedor() == null || factura.getCuentaProveedor() == null
				|| !nota.getCuentaProveedor().getId().equals(factura.getCuentaProveedor().getId())) {
			throw new BadRequestException("La nota de credito y la factura tienen que ser de la misma cuenta de proveedor");
		}
		if (descuentoDe(facturaId, notaId) + nz(nota.getMonto()) > nz(factura.getMonto()) + TOLERANCIA) {
			throw new BadRequestException("Las notas de credito no pueden superar el monto de la factura");
		}
		Integer anterior = nota.getAplicadaAFacturaId();
		if (anterior != null && !anterior.equals(facturaId)) {
			validarQueSePuedeQuitarDe(anterior);
		}
		nota.setAplicadaAFacturaId(facturaId);
		nota.setAplicada(true);
		repository.save(nota);
		if (anterior != null && !anterior.equals(facturaId)) {
			ajustarGasto(anterior);
		}
		ajustarGasto(facturaId);
		logger.info("Nota de credito '{}' aplicada a la factura '{}'", notaId, facturaId);
		return completarNotasCredito(List.of(nota)).get(0);
	}

	/**
	 * Atajo desde la factura: crea la nota de credito con la misma cuenta y el mismo tipo, y la
	 * aplica en el mismo paso. Todo en una transaccion: si el monto supera lo que queda de la
	 * factura, no queda una nota suelta cargada.
	 */
	@Transactional
	public Factura crearNotaCredito(Integer facturaId, FacturaRequestDTO dto) {
		Factura factura = buscarPorId(facturaId);
		if (factura.isNotaCredito()) {
			throw new BadRequestException("Una nota de credito se aplica a una factura, no a otra nota de credito");
		}
		if (factura.getCuentaProveedor() == null) {
			throw new BadRequestException("La factura no tiene cuenta de proveedor");
		}
		dto.setTipo(factura.getTipo());
		dto.setCuentaProveedorId(factura.getCuentaProveedor().getId());
		dto.setNotaCredito(true);
		Factura nota = create(dto);
		return aplicarNotaCredito(nota.getId(), facturaId);
	}

	/** Deja la nota de credito libre otra vez: la factura vuelve a salir de Caja por su monto completo. */
	@Transactional
	public Factura quitarNotaCredito(Integer notaId) {
		Factura nota = buscarPorId(notaId);
		if (!nota.isNotaCredito()) {
			throw new BadRequestException("Solo una nota de credito se puede quitar de una factura");
		}
		Integer anterior = nota.getAplicadaAFacturaId();
		if (anterior != null) {
			validarQueSePuedeQuitarDe(anterior);
		}
		nota.setAplicadaAFacturaId(null);
		nota.setAplicada(false);
		repository.save(nota);
		if (anterior != null) {
			ajustarGasto(anterior);
		}
		logger.info("Nota de credito '{}' quitada de la factura '{}'", notaId, anterior);
		return nota;
	}

	/**
	 * Una factura saldada con notas de credito quedo pagada sin medio: si perdiera una nota,
	 * habria plata pagada que no sale de ninguna cuenta de Caja.
	 */
	private void validarQueSePuedeQuitarDe(Integer facturaId) {
		Factura factura = buscarPorId(facturaId);
		if (factura.isPagada() && factura.getMedioPago() == null) {
			throw new BadRequestException("La factura " + factura.getNumero()
					+ " se saldo con sus notas de credito, sin pago: no se le puede quitar una nota");
		}
	}

	/**
	 * Si la factura ya se pago y genero un Gasto de mercaderia, lo deja en lo que de verdad se
	 * pago. El gasto queda en la fecha del pago: corrige ese mes, que es el que lo tenia mal.
	 */
	private void ajustarGasto(Integer facturaId) {
		gastoRepository.findFirstByFacturaId(facturaId).ifPresent(gasto -> {
			Factura factura = buscarPorId(facturaId);
			gasto.setMonto(redondear(nz(factura.getMonto()) - descuentoDe(facturaId, null)));
			gastoRepository.save(gasto);
		});
	}

	private static double nz(Double valor) {
		return valor == null ? 0 : valor;
	}

	/**
	 * Lo vendido de una cuenta de proveedor que todavia no se asigno a ninguna factura: de
	 * mostrador (VentaItem) y vendido en consignacion por un comercio (RemitoItem de un remito
	 * VENTA_CONSIGNACION), mezclados y ordenados por fecha.
	 */
	@Transactional(readOnly = true)
	public List<PendienteFacturarDTO> pendientesDeFacturar(Integer cuentaProveedorId) {
		List<PendienteFacturarDTO> resultado = new ArrayList<>();
		for (VentaItem item : ventaItemRepository.pendientesDeFacturar(cuentaProveedorId)) {
			resultado.add(new PendienteFacturarDTO(PendienteFacturarDTO.ORIGEN_VENTA, item.getId(), null,
					item.getVenta().getFecha(), item.getLibro(), item.getIsbn(), item.getCantidad(), item.getPrecio(),
					item.getMargenPct(), item.getMontoAFacturar()));
		}
		for (RemitoItem item : remitoItemRepository.pendientesDeFacturar(cuentaProveedorId)) {
			resultado.add(new PendienteFacturarDTO(PendienteFacturarDTO.ORIGEN_CONSIGNACION, item.getRi_remito_item_k(),
					item.getRi_remito_re().getRe_comercio_cm().getDescripcion(), fechaVentaDe(item),
					item.getRi_nombre_libro(), item.getRi_isbn(), item.getRi_cantidad(), item.getPrecioVigente(),
					item.getMargenPct(), item.getMontoAFacturar()));
		}
		resultado.sort(Comparator.comparing(PendienteFacturarDTO::getFechaVenta));
		return resultado;
	}

	/** Remito.re_fecha es Date, a diferencia de Venta.fecha que ya es LocalDateTime. */
	private LocalDateTime fechaVentaDe(RemitoItem item) {
		Date fecha = item.getRi_remito_re().getRe_fecha();
		return fecha == null ? null : LocalDateTime.ofInstant(fecha.toInstant(), ZoneId.systemDefault());
	}

	/**
	 * Marca items vendidos (de mostrador o vendidos en consignacion por un comercio) como
	 * cubiertos por una factura que ya llego. Permite corregir el margen de cada item en el mismo
	 * paso: es justo cuando llega la factura real que se sabe el porcentaje exacto, que puede no
	 * coincidir con el estimado de la cuenta de proveedor.
	 *
	 * Nunca borra nada: el item sigue existiendo, solo deja de estar pendiente.
	 */
	@Transactional
	public void asignar(Integer facturaId, AsignarFacturaDTO pedido) {
		Factura factura = buscarPorId(facturaId);
		if (factura.isNotaCredito()) {
			throw new BadRequestException("Una nota de credito no tiene libros pendientes para asignar");
		}
		if (!Factura.TIPO_CONSIGNACION.equals(factura.getTipo())) {
			throw new BadRequestException("Esta factura es de compra en firme, no tiene libros pendientes para asignar");
		}
		if (pedido.getItems() == null || pedido.getItems().isEmpty()) {
			throw new BadRequestException("No hay items para asignar");
		}

		Map<Integer, Double> margenesVenta = new HashMap<>();
		Map<Integer, Double> margenesConsignacion = new HashMap<>();
		List<Integer> idsVenta = new ArrayList<>();
		List<Integer> idsConsignacion = new ArrayList<>();
		for (AsignarFacturaDTO.ItemAsignado item : pedido.getItems()) {
			if (PendienteFacturarDTO.ORIGEN_CONSIGNACION.equals(item.getOrigen())) {
				idsConsignacion.add(item.getItemId());
				if (item.getMargenPct() != null) {
					margenesConsignacion.put(item.getItemId(), item.getMargenPct());
				}
			} else {
				idsVenta.add(item.getItemId());
				if (item.getMargenPct() != null) {
					margenesVenta.put(item.getItemId(), item.getMargenPct());
				}
			}
		}

		int asignados = 0;
		if (!idsVenta.isEmpty()) {
			List<VentaItem> items = ventaItemRepository.findByIdIn(idsVenta);
			if (items.size() != idsVenta.size()) {
				throw new ResourceNotFoundException("VentaItem", "id", idsVenta);
			}
			for (VentaItem item : items) {
				if (item.getFactura() != null) {
					throw new BadRequestException("El item '" + item.getId() + "' ya esta asignado a una factura");
				}
				if (item.getCuentaProveedor() == null
						|| !item.getCuentaProveedor().getId().equals(factura.getCuentaProveedor().getId())) {
					throw new BadRequestException("El item '" + item.getId()
							+ "' no corresponde a la cuenta de proveedor de esta factura");
				}
				if (margenesVenta.containsKey(item.getId())) {
					item.setMargenPct(margenesVenta.get(item.getId()));
				}
				item.setFactura(factura);
			}
			ventaItemRepository.saveAll(items);
			asignados += items.size();
		}

		if (!idsConsignacion.isEmpty()) {
			List<RemitoItem> items = remitoItemRepository.buscarPorId(idsConsignacion);
			if (items.size() != idsConsignacion.size()) {
				throw new ResourceNotFoundException("RemitoItem", "id", idsConsignacion);
			}
			for (RemitoItem item : items) {
				if (item.getFactura() != null) {
					throw new BadRequestException("El item '" + item.getRi_remito_item_k() + "' ya esta asignado a una factura");
				}
				if (item.getCuentaProveedor() == null
						|| !item.getCuentaProveedor().getId().equals(factura.getCuentaProveedor().getId())) {
					throw new BadRequestException("El item '" + item.getRi_remito_item_k()
							+ "' no corresponde a la cuenta de proveedor de esta factura");
				}
				if (margenesConsignacion.containsKey(item.getRi_remito_item_k())) {
					item.setMargenPct(margenesConsignacion.get(item.getRi_remito_item_k()));
				}
				item.setFactura(factura);
			}
			remitoItemRepository.saveAll(items);
			asignados += items.size();
		}

		logger.info("Factura '{}' asignada a {} items", facturaId, asignados);
	}

	/**
	 * Mismo formato que FacturasProveedorComponent.destinatario en el frontend. Null-safe porque
	 * una factura de COMPRA cargada antes de esta unificacion (con el modelo viejo, por
	 * distribuidoraId) puede no tener cuentaProveedor: esa referencia ya no existe.
	 */
	private String descripcionCuenta(CuentaProveedor cuenta) {
		if (cuenta == null) {
			return "";
		}
		String base = cuenta.getDistribuidora().getDescripcion();
		return cuenta.getTitular() != null ? base + " (" + cuenta.getTitular() + ")" : base;
	}

	private Date parseFecha(String fecha) {
		if (fecha == null || fecha.trim().isEmpty()) {
			return null;
		}
		try {
			return new SimpleDateFormat("yyyy-MM-dd").parse(fecha.trim());
		} catch (ParseException e) {
			throw new BadRequestException("Fecha invalida: " + fecha);
		}
	}
}
