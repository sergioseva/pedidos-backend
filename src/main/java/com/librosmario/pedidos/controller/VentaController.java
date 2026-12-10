package com.librosmario.pedidos.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.entity.Venta;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.VentaHistorialDTO;
import com.librosmario.pedidos.payload.VentaConsignacionDTO;
import com.librosmario.pedidos.service.VentaConsignacionService;
import com.librosmario.pedidos.payload.VentaPorDiaDTO;
import com.librosmario.pedidos.payload.VentaResumenDTO;
import com.librosmario.pedidos.service.VentaService;

/**
 * Recording a sale is open to any logged-in user -- whoever is at the counter must be able to ring
 * one up. Reading them back is admin-only: the money is management's business.
 *
 * Everything lives under /ventas rather than splitting the reports under /api/admin/*: the proxy
 * rewrites those two prefixes differently, so one resource would end up with two base URLs.
 * @PreAuthorize is the actual enforcement and does not care about the path.
 *
 * Deliberately no blanket try/catch: RemitoController wraps everything into a 500, which turns
 * "cliente not found" into a server error. The @ResponseStatus exceptions map themselves.
 */
@RestController
public class VentaController {

	private static final Logger logger = LogManager.getLogger(VentaController.class);

	@Autowired
	VentaConsignacionService ventaConsignacionService;

	@Autowired
	VentaService service;

	@PostMapping(value = "/ventas")
	public ResponseEntity<Venta> createVenta(@RequestBody Venta venta) {
		logger.info("Registrando venta con {} items", venta.getItems() == null ? 0 : venta.getItems().size());
		return ResponseEntity.status(HttpStatus.CREATED).body(service.createVenta(venta));
	}

	/** Tambien CONTABLE: Caja ya le muestra el resumen de la venta, este es solo el detalle completo. */
	@GetMapping(value = "/ventas/{id}")
	@PreAuthorize("hasAnyRole('ADMIN', 'CONTABLE')")
	public ResponseEntity<Venta> findById(@PathVariable Integer id) {
		return ResponseEntity.ok(service.findById(id));
	}

	/**
	 * El historial lo puede ver cualquier usuario (un empleado tiene que poder consultar que se
	 * vendio), pero solo el admin lo ve entero: al resto le llegan solo las ventas de hoy y de ayer,
	 * y sin cuenta de proveedor, margen ni factura (ver {@link VentaHistorialDTO}).
	 */
	@GetMapping(value = "/ventas/search/findByAll")
	public ResponseEntity<List<?>> findByAll(@RequestParam(required = false) String libro,
												@RequestParam(required = false) String cliente,
												@RequestParam(required = false) String isbn,
												@RequestParam(required = false) String fechaDesde,
												@RequestParam(required = false) String fechaHasta) {
		if (esAdmin()) {
			return ResponseEntity.ok(service.findByAll(libro, cliente, isbn, fechaDesde, fechaHasta));
		}
		String[] rango = rangoDeEmpleado(fechaDesde, fechaHasta);
		if (rango == null) {
			return ResponseEntity.ok(List.of());
		}
		return ResponseEntity.ok(aHistorial(service.findByAll(libro, cliente, isbn, rango[0], rango[1])));
	}

	/** Mismo criterio que findByAll: el admin todo, el resto hoy y ayer sin lo contable. */
	@GetMapping(value = "/ventas/search/findByAny")
	public ResponseEntity<List<?>> findByAny(@RequestParam(required = false) String parametro,
												 @RequestParam(required = false) String fechaDesde,
												 @RequestParam(required = false) String fechaHasta) {
		if (esAdmin()) {
			return ResponseEntity.ok(service.findByAny(parametro, fechaDesde, fechaHasta));
		}
		String[] rango = rangoDeEmpleado(fechaDesde, fechaHasta);
		if (rango == null) {
			return ResponseEntity.ok(List.of());
		}
		return ResponseEntity.ok(aHistorial(service.findByAny(parametro, rango[0], rango[1])));
	}

	@GetMapping(value = "/ventas/estadisticas/porDia")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<List<VentaPorDiaDTO>> ventasPorDia(@RequestParam(required = false) String fechaDesde,
															 @RequestParam(required = false) String fechaHasta) {
		return ResponseEntity.ok(service.ventasPorDia(fechaDesde, fechaHasta));
	}

	@GetMapping(value = "/ventas/estadisticas/resumen")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<VentaResumenDTO> resumen(@RequestParam(required = false) String fechaDesde,
												   @RequestParam(required = false) String fechaHasta) {
		return ResponseEntity.ok(service.resumen(fechaDesde, fechaHasta));
	}

	/** Downloads the filtered ventas as an .xlsx. Admin-only, like the rest of the reporting. */
	@GetMapping(value = "/ventas/reporte")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<byte[]> reporte(@RequestParam(required = false) String parametro,
										  @RequestParam(required = false) String fechaDesde,
										  @RequestParam(required = false) String fechaHasta) {
		byte[] xlsx = service.generarReporte(parametro, fechaDesde, fechaHasta);
		String nombre = "ventas" + (fechaDesde != null && !fechaDesde.isEmpty() ? "_" + fechaDesde : "")
				+ (fechaHasta != null && !fechaHasta.isEmpty() ? "_a_" + fechaHasta : "") + ".xlsx";
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
				.contentType(MediaType.parseMediaType(
						"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
				.body(xlsx);
	}

	/**
	 * A mis-scan needs an escape hatch, and deleting leaves an obvious hole rather than a quiet
	 * rewrite. There is intentionally no update: a sales record that can be edited is not evidence.
	 */
	@DeleteMapping(value = "/ventas/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> deleteVenta(@PathVariable Integer id) {
		service.deleteVenta(id);
		return ResponseEntity.noContent().build();
	}

	/**
	 * Las ventas en consignacion del periodo, para el mismo listado. Mismo criterio de acceso:
	 * el admin todo, con proveedor y margen; el resto hoy y ayer, sin lo contable.
	 */
	@GetMapping(value = "/ventas/consignacion")
	public ResponseEntity<List<VentaConsignacionDTO>> ventasEnConsignacion(@RequestParam(required = false) String parametro,
			@RequestParam(required = false) String fechaDesde,
			@RequestParam(required = false) String fechaHasta) {
		if (esAdmin()) {
			return ResponseEntity.ok(ventaConsignacionService.buscar(parametro,
					fechaDesde == null ? LocalDate.now().minusDays(30).toString() : fechaDesde,
					fechaHasta == null ? LocalDate.now().toString() : fechaHasta, true));
		}
		String[] rango = rangoDeEmpleado(fechaDesde, fechaHasta);
		if (rango == null) {
			return ResponseEntity.ok(List.of());
		}
		return ResponseEntity.ok(ventaConsignacionService.buscar(parametro, rango[0], rango[1], false));
	}

	private boolean esAdmin() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		return auth != null && auth.getAuthorities().stream()
				.anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
	}

	private List<VentaHistorialDTO> aHistorial(List<Venta> ventas) {
		return ventas.stream().map(VentaHistorialDTO::new).toList();
	}

	/**
	 * Un empleado ve solo las ventas de ayer y de hoy. Lo que pida se recorta a ese rango (sin
	 * fechas, es el rango entero) en vez de rechazarse, asi la pantalla no tiene que saber la regla
	 * para no fallar. Null si lo pedido cae entero fuera: no hay nada que mostrarle.
	 */
	private String[] rangoDeEmpleado(String fechaDesde, String fechaHasta) {
		LocalDate hoy = LocalDate.now();
		LocalDate ayer = hoy.minusDays(1);
		LocalDate desde = fechaDesde == null || fechaDesde.isBlank() ? ayer : parsear(fechaDesde);
		LocalDate hasta = fechaHasta == null || fechaHasta.isBlank() ? hoy : parsear(fechaHasta);
		if (desde.isBefore(ayer)) {
			desde = ayer;
		}
		if (hasta.isAfter(hoy)) {
			hasta = hoy;
		}
		if (desde.isAfter(hasta)) {
			return null;
		}
		return new String[] { desde.toString(), hasta.toString() };
	}

	private LocalDate parsear(String fecha) {
		try {
			return LocalDate.parse(fecha.trim());
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: '" + fecha + "'. Formato esperado yyyy-MM-dd");
		}
	}
}
