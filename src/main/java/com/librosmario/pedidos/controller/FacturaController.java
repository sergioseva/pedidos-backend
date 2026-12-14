package com.librosmario.pedidos.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.entity.Factura;
import com.librosmario.pedidos.payload.AsignarFacturaDTO;
import com.librosmario.pedidos.payload.FacturaRequestDTO;
import com.librosmario.pedidos.payload.FacturaUpdateDTO;
import com.librosmario.pedidos.payload.PendienteFacturarDTO;
import com.librosmario.pedidos.service.FacturaService;

/**
 * Sin try/catch a proposito, como el resto de los controladores nuevos de contabilidad: las
 * excepciones de negocio tienen su propio @ResponseStatus y envolverlas en un 500 lo taparia.
 *
 * Sin @PreAuthorize a diferencia de Caja/Gastos/Socios/CierreCaja: cargar una factura y asignarle
 * lo pendiente de facturar es parte del trabajo normal de cualquier usuario autenticado, no solo
 * de un admin o un contable.
 */
@RestController
public class FacturaController {

	@Autowired
	FacturaService service;

	@GetMapping(value = "/facturas")
	public ResponseEntity<List<Factura>> buscar(@RequestParam(required = false) String tipo,
			@RequestParam(required = false) Integer cuentaProveedorId,
			@RequestParam(required = false) Integer distribuidoraId) {
		return ResponseEntity.ok(service.buscar(tipo, cuentaProveedorId, distribuidoraId));
	}

	@GetMapping(value = "/facturas/{id}")
	public ResponseEntity<Factura> getById(@PathVariable Integer id) {
		return ResponseEntity.ok(service.findById(id));
	}

	@PostMapping(value = "/facturas", consumes = {"application/json"})
	public ResponseEntity<Factura> create(@RequestBody FacturaRequestDTO factura) {
		return new ResponseEntity<>(service.create(factura), HttpStatus.CREATED);
	}

	@PutMapping(value = "/facturas/{id}", consumes = {"application/json"})
	public ResponseEntity<Factura> update(@PathVariable Integer id, @RequestBody FacturaUpdateDTO factura) {
		return ResponseEntity.ok(service.update(id, factura));
	}

	@DeleteMapping(value = "/facturas/{id}")
	public ResponseEntity<Void> delete(@PathVariable Integer id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}

	@PostMapping(value = "/facturas/{id}/pagar")
	public ResponseEntity<Void> marcarPagada(@PathVariable Integer id, @RequestParam String fechaPago,
			@RequestParam(required = false) String medioPago) {
		// Sin medio solo vale si las notas de credito saldan la factura (ver FacturaService.marcarPagada).
		service.marcarPagada(id, fechaPago, medioPago);
		return ResponseEntity.noContent().build();
	}

	/** Descuenta una nota de credito (id) del pago de una factura de la misma cuenta. */
	@PostMapping(value = "/facturas/{id}/aplicar")
	public ResponseEntity<Factura> aplicarNotaCredito(@PathVariable Integer id, @RequestParam Integer facturaId) {
		return ResponseEntity.ok(service.aplicarNotaCredito(id, facturaId));
	}

	/**
	 * Carga una nota de credito ya aplicada a la factura (id): numero, fecha y monto vienen en el
	 * cuerpo; tipo y cuenta salen de la factura.
	 */
	@PostMapping(value = "/facturas/{id}/notacredito")
	public ResponseEntity<Factura> crearNotaCredito(@PathVariable Integer id, @RequestBody FacturaRequestDTO dto) {
		return ResponseEntity.status(HttpStatus.CREATED).body(service.crearNotaCredito(id, dto));
	}

	/** Deja la nota de credito (id) sin aplicar: la factura vuelve a su monto completo. */
	@DeleteMapping(value = "/facturas/{id}/aplicar")
	public ResponseEntity<Factura> quitarNotaCredito(@PathVariable Integer id) {
		return ResponseEntity.ok(service.quitarNotaCredito(id));
	}

	/** Lo vendido de una cuenta de proveedor que todavia no se asigno a ninguna factura. */
	@GetMapping(value = "/facturas/pendientes")
	public ResponseEntity<List<PendienteFacturarDTO>> pendientesDeFacturar(
			@RequestParam(required = false) Integer cuentaProveedorId) {
		return ResponseEntity.ok(service.pendientesDeFacturar(cuentaProveedorId));
	}

	/** Asigna items ya vendidos a una factura que llego, con margen corregido si corresponde. */
	@PostMapping(value = "/facturas/{id}/asignar", consumes = {"application/json"})
	public ResponseEntity<Void> asignar(@PathVariable Integer id, @RequestBody AsignarFacturaDTO pedido) {
		service.asignar(id, pedido);
		return ResponseEntity.noContent().build();
	}
}
