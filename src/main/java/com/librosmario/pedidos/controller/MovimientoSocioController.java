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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.entity.MovimientoSocio;
import com.librosmario.pedidos.payload.MovimientoSocioRequestDTO;
import com.librosmario.pedidos.payload.SaldoSocioDTO;
import com.librosmario.pedidos.service.MovimientoSocioService;

@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'CONTABLE')")
public class MovimientoSocioController {

	@Autowired
	MovimientoSocioService service;

	/** Todos los filtros son opcionales: sin rango de fechas trae todos los movimientos cargados. */
	@GetMapping(value = "/movimientossocio")
	public ResponseEntity<List<MovimientoSocio>> buscar(@Param("fechaDesde") String fechaDesde,
			@Param("fechaHasta") String fechaHasta,
			@Param("socio") String socio) {
		return ResponseEntity.ok(service.buscar(fechaDesde, fechaHasta, socio));
	}

	/** El saldo de cada socio, para las tarjetas de resumen. */
	@GetMapping(value = "/movimientossocio/saldos")
	public ResponseEntity<List<SaldoSocioDTO>> saldos() {
		return ResponseEntity.ok(service.saldos());
	}

	@GetMapping(value = "/movimientossocio/{id}")
	public ResponseEntity<MovimientoSocio> getById(@PathVariable Integer id) {
		return ResponseEntity.ok(service.findById(id));
	}

	/** Sin try/catch: un socio, tipo o monto invalido tiene que llegar como 400, no como 500. */
	@PostMapping(value = "/movimientossocio", consumes = {"application/json"})
	public ResponseEntity<MovimientoSocio> create(@RequestBody MovimientoSocioRequestDTO movimiento) {
		return new ResponseEntity<>(service.create(movimiento), HttpStatus.CREATED);
	}

	@DeleteMapping(value = "/movimientossocio/{id}")
	public ResponseEntity<Void> delete(@PathVariable Integer id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}
}
