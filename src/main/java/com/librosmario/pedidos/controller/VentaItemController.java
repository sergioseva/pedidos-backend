package com.librosmario.pedidos.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.payload.ActualizarProveedorItemDTO;
import com.librosmario.pedidos.service.VentaService;

/**
 * Correccion puntual de metadata de un item ya vendido. No hay un update general de Venta a
 * proposito (ver VentaController): esto es la unica excepcion, acotada a un campo que no es
 * evidencia de lo cobrado.
 */
@RestController
public class VentaItemController {

	@Autowired
	VentaService service;

	@PutMapping(value = "/ventaitems/{id}/proveedor", consumes = {"application/json"})
	public ResponseEntity<Void> actualizarProveedor(@PathVariable Integer id,
			@RequestBody ActualizarProveedorItemDTO dto) {
		service.actualizarCuentaProveedor(id, dto.getCuentaProveedorId(), dto.getMargenPct());
		return ResponseEntity.noContent().build();
	}
}
