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
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.payload.ResumenCuentaProveedorDTO;
import com.librosmario.pedidos.service.CuentaProveedorService;

@RestController
public class CuentaProveedorController {

	@Autowired
	CuentaProveedorService service;

	@GetMapping(value = "/cuentasproveedor")
	public ResponseEntity<List<CuentaProveedor>> getAll() {
		return ResponseEntity.ok(service.findAll());
	}

	/** Cada cuenta de proveedor con lo que tiene pendiente de facturar, para elegir sabiendo. */
	@GetMapping(value = "/cuentasproveedor/pendiente")
	public ResponseEntity<List<ResumenCuentaProveedorDTO>> resumenPendienteDeFacturar() {
		return ResponseEntity.ok(service.resumenPendienteDeFacturar());
	}

	@GetMapping(value = "/cuentasproveedor/{id}")
	public ResponseEntity<CuentaProveedor> getById(@PathVariable Integer id) {
		return ResponseEntity.ok(service.findById(id));
	}

	/**
	 * Sin try/catch a proposito, a diferencia de otros controladores CRUD de este proyecto: el
	 * servicio valida con {@code BadRequestException} (falta la distribuidora), y envolver todo
	 * en un 500 generico la convertiria en eso, tapando el 400 que su propio
	 * {@code @ResponseStatus} ya resuelve.
	 */
	@PostMapping(value = "/cuentasproveedor", consumes = {"application/json"})
	public ResponseEntity<CuentaProveedor> create(@RequestBody CuentaProveedor cuentaProveedor) {
		CuentaProveedor created = service.create(cuentaProveedor);
		return new ResponseEntity<>(created, HttpStatus.CREATED);
	}

	@PutMapping(value = "/cuentasproveedor/{id}", consumes = {"application/json"})
	public ResponseEntity<CuentaProveedor> update(@PathVariable Integer id, @RequestBody CuentaProveedor cuentaProveedor) {
		return ResponseEntity.ok(service.update(id, cuentaProveedor));
	}

	@DeleteMapping(value = "/cuentasproveedor/{id}")
	public ResponseEntity<Void> delete(@PathVariable Integer id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}
}
