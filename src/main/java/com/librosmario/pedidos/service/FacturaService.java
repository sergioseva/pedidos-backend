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
import com.librosmario.pedidos.entity.VentaItem;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.payload.AsignarFacturaDTO;
import com.librosmario.pedidos.payload.FacturaRequestDTO;
import com.librosmario.pedidos.payload.PendienteFacturarDTO;
import com.librosmario.pedidos.repository.CuentaProveedorRepository;
import com.librosmario.pedidos.repository.FacturaRepository;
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

	public List<Factura> buscar(Integer cuentaProveedorId) {
		return repository.buscar(cuentaProveedorId);
	}

	public Factura findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Factura", "id", id));
	}

	public Factura create(FacturaRequestDTO dto) {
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
		factura.setCuentaProveedor(cuentaProveedor);
		factura.setNumero(dto.getNumero().trim());
		factura.setFecha(parseFecha(dto.getFecha()));
		factura.setVencimiento(parseFecha(dto.getVencimiento()));
		factura.setMonto(dto.getMonto());
		factura = repository.save(factura);
		logger.info("Factura '{}' creada para cuenta de proveedor '{}'", factura.getId(), cuentaProveedor.getId());
		return factura;
	}

	/** Solo se puede borrar una factura sin libros asignados: una vez asignada es un documento real. */
	@Transactional
	public void delete(Integer id) {
		Factura factura = findById(id);
		if (ventaItemRepository.existsByFacturaId(id)) {
			throw new BadRequestException("No se puede borrar una factura con libros ya asignados");
		}
		repository.delete(factura);
		logger.info("Factura '{}' borrada", id);
	}

	@Transactional
	public void marcarPagada(Integer id, String fechaPago) {
		Factura factura = findById(id);
		factura.setPagada(true);
		factura.setFechaPago(parseFecha(fechaPago));
		repository.save(factura);
		logger.info("Factura '{}' marcada como pagada", id);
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
