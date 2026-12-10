package com.librosmario.pedidos.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.payload.ActualizarProveedorItemDTO;
import com.librosmario.pedidos.service.VentaService;
import com.librosmario.pedidos.service.VentaConsignacionService;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Correccion puntual de metadata de un item ya vendido. No hay un update general de Venta a
 * proposito (ver VentaController): esto es la unica excepcion, acotada a un campo que no es
 * evidencia de lo cobrado.
 */
@RestController
public class VentaItemController {

	@Autowired
	VentaService service;

	@Autowired
	VentaConsignacionService ventaConsignacionService;

	/**
	 * Lo mismo para un libro vendido en consignacion (un item de un remito VENTA_CONSIGNACION):
	 * si en la entrega no se cargo el proveedor, la venta queda sin el y no entra en Pendientes de
	 * Facturar. Solo admin, como el resto de lo contable de Consulta de Ventas.
	 */
	@PreAuthorize("hasRole('ADMIN')")
	@PutMapping(value = "/remitoitems/{id}/proveedor", consumes = {"application/json"})
	public ResponseEntity<Void> actualizarProveedorConsignacion(@PathVariable Integer id,
			@RequestBody ActualizarProveedorItemDTO dto) {
		ventaConsignacionService.actualizarCuentaProveedor(id, dto.getCuentaProveedorId(), dto.getMargenPct());
		return ResponseEntity.noContent().build();
	}

	@PutMapping(value = "/ventaitems/{id}/proveedor", consumes = {"application/json"})
	public ResponseEntity<Void> actualizarProveedor(@PathVariable Integer id,
			@RequestBody ActualizarProveedorItemDTO dto) {
		service.actualizarCuentaProveedor(id, dto.getCuentaProveedorId(), dto.getMargenPct());
		return ResponseEntity.noContent().build();
	}
}
