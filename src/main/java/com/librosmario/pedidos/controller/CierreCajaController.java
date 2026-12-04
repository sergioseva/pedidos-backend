package com.librosmario.pedidos.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.repository.query.Param;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.librosmario.pedidos.payload.CierreCajaDTO;
import com.librosmario.pedidos.payload.CierreCajaRequestDTO;
import com.librosmario.pedidos.payload.ResultadoMensualDTO;
import com.librosmario.pedidos.service.CierreCajaService;
import com.librosmario.pedidos.service.ResultadoMensualService;

@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'CONTABLE')")
public class CierreCajaController {

	@Autowired
	CierreCajaService cierreCajaService;

	@Autowired
	ResultadoMensualService resultadoMensualService;

	/** `mes` en 'yyyy-MM' o 'yyyy-MM-dd'. Si todavia no se cargo nada, vuelve con guardado=false. */
	@GetMapping(value = "/cierrecaja")
	public ResponseEntity<CierreCajaDTO> obtener(@Param("mes") String mes) {
		return ResponseEntity.ok(cierreCajaService.obtener(mes));
	}

	/** Sin try/catch: un mes invalido tiene que llegar como 400, no como 500. */
	@PostMapping(value = "/cierrecaja", consumes = {"application/json"})
	public ResponseEntity<CierreCajaDTO> guardar(@RequestBody CierreCajaRequestDTO cierre) {
		return ResponseEntity.ok(cierreCajaService.guardar(cierre));
	}

	@GetMapping(value = "/resultadomensual")
	public ResponseEntity<ResultadoMensualDTO> resultadoMensual(@Param("mes") String mes) {
		return ResponseEntity.ok(resultadoMensualService.calcular(mes));
	}
}
