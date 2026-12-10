package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.entity.Remito;
import com.librosmario.pedidos.entity.RemitoItem;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.payload.VentaConsignacionDTO;
import com.librosmario.pedidos.repository.CuentaProveedorRepository;
import com.librosmario.pedidos.repository.RemitoItemRepository;

/**
 * Las ventas en consignacion vistas desde Consulta de Ventas, y la correccion de su proveedor.
 *
 * El proveedor de cada libro vendido se copia, al liquidar, de la entrega en consignacion. Si en
 * la entrega no se habia cargado, la venta queda sin proveedor y no entra en Pendientes de
 * Facturar; y la unica correccion que habia (RemitoService.actualizarCuentaProveedor, por titulo)
 * toca solo las entregas, sobre titulos que el comercio todavia tiene: un titulo vendido entero
 * ya no aparece en Consignaciones Actuales. Esto corrige la venta misma, item por item.
 */
@Service
public class VentaConsignacionService {

	private static final Logger logger = LoggerFactory.getLogger(VentaConsignacionService.class);

	@Autowired
	RemitoItemRepository remitoItemRepository;

	@Autowired
	CuentaProveedorRepository cuentaProveedorRepository;

	@Transactional(readOnly = true)
	public List<VentaConsignacionDTO> buscar(String texto, String fechaDesde, String fechaHasta, boolean contable) {
		LocalDate desde = parse(fechaDesde);
		LocalDate hasta = parse(fechaHasta);
		String patron = texto == null || texto.trim().isEmpty() ? null : "%" + texto.trim().toLowerCase() + "%";
		Map<Integer, VentaConsignacionDTO> porRemito = new LinkedHashMap<>();
		for (RemitoItem item : remitoItemRepository.ventasDeConsignacion(
				Date.from(desde.atStartOfDay(ZoneId.systemDefault()).toInstant()),
				Date.from(hasta.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant()), patron)) {
			porRemito.computeIfAbsent(item.getRi_remito_re().getRe_remito_k(), id -> new VentaConsignacionDTO(item))
					.agregar(item, contable);
		}
		return new ArrayList<>(porRemito.values());
	}

	/**
	 * Mismo criterio que VentaService.actualizarCuentaProveedor: margen null vuelve al default de
	 * la cuenta nueva; ya facturado queda fijo. Solo items de una venta en consignacion: en una
	 * entrega el proveedor se corrige por titulo (RemitoService), y un retiro no vendio nada.
	 */
	@Transactional
	public void actualizarCuentaProveedor(Integer remitoItemId, Integer cuentaProveedorId, Double margenPct) {
		RemitoItem item = remitoItemRepository.findById(remitoItemId)
				.orElseThrow(() -> new ResourceNotFoundException("RemitoItem", "id", remitoItemId));
		if (!Remito.TIPO_VENTA_CONSIGNACION.equals(item.getRi_remito_re().getRe_tipo())) {
			throw new BadRequestException("Solo se puede cambiar el proveedor de una venta en consignacion");
		}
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
		remitoItemRepository.save(item);
		logger.info("RemitoItem '{}' (venta en consignacion) cambiado a cuenta de proveedor '{}', margen '{}'",
				remitoItemId, cuentaProveedorId, item.getMargenPct());
	}

	private LocalDate parse(String fecha) {
		if (fecha == null || fecha.trim().isEmpty()) {
			throw new BadRequestException("Faltan las fechas del periodo");
		}
		try {
			return LocalDate.parse(fecha.trim());
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: '" + fecha + "'. Formato esperado yyyy-MM-dd");
		}
	}
}
