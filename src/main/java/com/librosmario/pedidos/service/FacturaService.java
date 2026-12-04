package com.librosmario.pedidos.service;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.entity.Factura;
import com.librosmario.pedidos.entity.Gasto;
import com.librosmario.pedidos.entity.MedioPago;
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
	GastoRepository gastoRepository;

	public List<Factura> buscar(String tipo, Integer cuentaProveedorId, Integer distribuidoraId) {
		return repository.buscar(tipo, cuentaProveedorId, distribuidoraId);
	}

	public Factura findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Factura", "id", id));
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
		factura.setAplicada(Boolean.TRUE.equals(dto.getAplicada()));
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
		Factura factura = findById(id);
		if (factura.isPagada()) {
			throw new BadRequestException("No se puede modificar una factura ya pagada");
		}
		if (dto.getTipo() == null || !Factura.TIPOS.contains(dto.getTipo())) {
			throw new BadRequestException("Tipo de factura invalido: " + dto.getTipo());
		}
		if (!dto.getTipo().equals(factura.getTipo()) && ventaItemRepository.existsByFacturaId(id)) {
			throw new BadRequestException(
					"No se puede cambiar el tipo: ya tiene libros asignados, que solo aplican a consignacion");
		}
		if (dto.getNumero() == null || dto.getNumero().trim().isEmpty()) {
			throw new BadRequestException("Falta el numero de factura");
		}
		if (dto.getMonto() == null || dto.getMonto() <= 0) {
			throw new BadRequestException("El monto tiene que ser mayor a cero");
		}
		factura.setTipo(dto.getTipo());
		factura.setNumero(dto.getNumero().trim());
		factura.setFecha(parseFecha(dto.getFecha()));
		factura.setVencimiento(parseFecha(dto.getVencimiento()));
		factura.setMonto(dto.getMonto());
		factura = repository.save(factura);
		logger.info("Factura '{}' modificada", factura.getId());
		return factura;
	}

	/**
	 * Una de CONSIGNACION solo se puede borrar sin libros asignados: una vez asignada es un
	 * documento real. Una de COMPRA no tiene libros para asignarle, pero una vez pagada ya generó
	 * un Gasto real -- borrarla la dejaria sin respaldo.
	 */
	@Transactional
	public void delete(Integer id) {
		Factura factura = findById(id);
		if (ventaItemRepository.existsByFacturaId(id)) {
			throw new BadRequestException("No se puede borrar una factura con libros ya asignados");
		}
		if (factura.isPagada()) {
			throw new BadRequestException("No se puede borrar una factura ya pagada");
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
		Factura factura = findById(id);
		if (factura.isNotaCredito()) {
			throw new BadRequestException("Una nota de credito no se paga, ya queda aplicada al cargarla");
		}
		if (factura.isPagada()) {
			throw new BadRequestException("La factura ya esta pagada");
		}
		Date fecha = parseFecha(fechaPago);
		if (fecha == null) {
			throw new BadRequestException("Falta la fecha de pago");
		}
		if (medioPago == null || !MedioPago.VALORES.contains(medioPago)) {
			throw new BadRequestException("Medio de pago invalido: " + medioPago);
		}
		factura.setPagada(true);
		factura.setFechaPago(fecha);
		factura.setMedioPago(medioPago);
		repository.save(factura);

		if (Factura.TIPO_COMPRA.equals(factura.getTipo())) {
			Gasto gasto = new Gasto();
			gasto.setFecha(fecha);
			gasto.setCategoria(Gasto.CATEGORIA_MERCADERIA);
			gasto.setMonto(factura.getMonto());
			gasto.setDetalle("Factura " + factura.getNumero() + " - " + descripcionCuenta(factura.getCuentaProveedor()));
			gastoRepository.save(gasto);
		}
		logger.info("Factura '{}' marcada como pagada", id);
	}

	/**
	 * Aclara si una nota de credito ya se uso para cubrir parte de un pago real, o si todavia
	 * esta pendiente de usar. Es manual a proposito: el sistema no sabe, ni le corresponde
	 * adivinar, contra que pago en particular se la aplico.
	 */
	@Transactional
	public Factura marcarAplicada(Integer id, boolean aplicada) {
		Factura factura = findById(id);
		if (!factura.isNotaCredito()) {
			throw new BadRequestException("Solo una nota de credito se puede marcar como aplicada");
		}
		factura.setAplicada(aplicada);
		factura = repository.save(factura);
		logger.info("Factura '{}' marcada como aplicada={}", id, aplicada);
		return factura;
	}

	/** Lo vendido de una cuenta de proveedor que todavia no se asigno a ninguna factura. */
	@Transactional(readOnly = true)
	public List<PendienteFacturarDTO> pendientesDeFacturar(Integer cuentaProveedorId) {
		List<VentaItem> items = ventaItemRepository.pendientesDeFacturar(cuentaProveedorId);
		List<PendienteFacturarDTO> resultado = new ArrayList<>();
		for (VentaItem item : items) {
			resultado.add(new PendienteFacturarDTO(item.getId(), item.getVenta().getFecha(), item.getLibro(),
					item.getIsbn(), item.getCantidad(), item.getPrecio(), item.getMargenPct(),
					item.getMontoAFacturar()));
		}
		return resultado;
	}

	/**
	 * Marca items vendidos como cubiertos por una factura que ya llego. Permite corregir el
	 * margen de cada item en el mismo paso: es justo cuando llega la factura real que se sabe el
	 * porcentaje exacto, que puede no coincidir con el estimado de la cuenta de proveedor.
	 *
	 * Nunca borra nada: el item sigue existiendo, solo deja de estar pendiente.
	 */
	@Transactional
	public void asignar(Integer facturaId, AsignarFacturaDTO pedido) {
		Factura factura = findById(facturaId);
		if (factura.isNotaCredito()) {
			throw new BadRequestException("Una nota de credito no tiene libros pendientes para asignar");
		}
		if (!Factura.TIPO_CONSIGNACION.equals(factura.getTipo())) {
			throw new BadRequestException("Esta factura es de compra en firme, no tiene libros pendientes para asignar");
		}
		if (pedido.getItems() == null || pedido.getItems().isEmpty()) {
			throw new BadRequestException("No hay items para asignar");
		}

		List<Integer> ids = pedido.getItems().stream()
				.map(AsignarFacturaDTO.ItemAsignado::getVentaItemId)
				.collect(Collectors.toList());
		List<VentaItem> items = ventaItemRepository.findByIdIn(ids);
		if (items.size() != ids.size()) {
			throw new ResourceNotFoundException("VentaItem", "id", ids);
		}

		Map<Integer, Double> margenesCorregidos = new HashMap<>();
		for (AsignarFacturaDTO.ItemAsignado item : pedido.getItems()) {
			if (item.getMargenPct() != null) {
				margenesCorregidos.put(item.getVentaItemId(), item.getMargenPct());
			}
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
			if (margenesCorregidos.containsKey(item.getId())) {
				item.setMargenPct(margenesCorregidos.get(item.getId()));
			}
			item.setFactura(factura);
		}
		ventaItemRepository.saveAll(items);
		logger.info("Factura '{}' asignada a {} items", facturaId, items.size());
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
