package com.librosmario.pedidos.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.repository.query.Param;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.entity.Gasto;
import com.librosmario.pedidos.service.GastoService;

@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'CONTABLE')")
public class GastoController {

	@Autowired
	GastoService service;

	/** Todos los filtros son opcionales: sin rango de fechas trae todos los gastos cargados. */
	@GetMapping(value = "/gastos")
	public ResponseEntity<List<Gasto>> buscar(@Param("fechaDesde") String fechaDesde,
			@Param("fechaHasta") String fechaHasta,
			@Param("categoria") String categoria) {
		return ResponseEntity.ok(service.buscar(fechaDesde, fechaHasta, categoria));
	}

	@GetMapping(value = "/gastos/{id}")
	public ResponseEntity<Gasto> getById(@PathVariable Integer id) {
		return ResponseEntity.ok(service.findById(id));
	}

	/** Sin try/catch: el monto o la categoria invalidos tienen que llegar como 400, no como 500. */
	@PostMapping(value = "/gastos", consumes = {"application/json"})
	public ResponseEntity<Gasto> create(@RequestBody Gasto gasto) {
		return new ResponseEntity<>(service.create(gasto), HttpStatus.CREATED);
	}

	@PutMapping(value = "/gastos/{id}", consumes = {"application/json"})
	public ResponseEntity<Gasto> update(@PathVariable Integer id, @RequestBody Gasto gasto) {
		return ResponseEntity.ok(service.update(id, gasto));
	}

	@DeleteMapping(value = "/gastos/{id}")
	public ResponseEntity<Void> delete(@PathVariable Integer id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}
}
