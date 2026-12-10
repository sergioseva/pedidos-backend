package com.librosmario.pedidos.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

import com.librosmario.pedidos.entity.MovimientoCaja;
import com.librosmario.pedidos.payload.DetalleCajaDTO;
import com.librosmario.pedidos.payload.MovimientoCajaRequestDTO;
import com.librosmario.pedidos.payload.ResumenCajaDTO;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.SaldoCuentaDTO;
import com.librosmario.pedidos.payload.SaldosCajaDTO;
import com.librosmario.pedidos.service.CajaService;
import com.librosmario.pedidos.service.SaldoCajaService;

/** Sin try/catch a proposito, como el resto de los controladores de contabilidad: las excepciones de negocio ya tienen su @ResponseStatus. */
@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'CONTABLE')")
public class CajaController {

	@Autowired
	CajaService service;

	@Autowired
	SaldoCajaService saldoService;

	/** Todos los filtros son opcionales: sin rango de fechas trae todos los movimientos cargados. */
	@GetMapping(value = "/caja")
	public ResponseEntity<List<MovimientoCaja>> buscar(@Param("fechaDesde") String fechaDesde,
			@Param("fechaHasta") String fechaHasta,
			@Param("medioPago") String medioPago) {
		return ResponseEntity.ok(service.buscar(fechaDesde, fechaHasta, medioPago));
	}

	/** Lo que entro por cada medio de pago en el periodo: ventas de mostrador + lo cargado a mano. */
	@GetMapping(value = "/caja/resumen")
	public ResponseEntity<List<ResumenCajaDTO>> resumen(@Param("fechaDesde") String fechaDesde,
			@Param("fechaHasta") String fechaHasta) {
		return ResponseEntity.ok(service.resumen(fechaDesde, fechaHasta));
	}

	/** Los movimientos concretos (ventas, cobros de consignacion, cargas manuales) detras del resumen. */
	@GetMapping(value = "/caja/detalle")
	public ResponseEntity<List<DetalleCajaDTO>> detalle(@Param("fechaDesde") String fechaDesde,
			@Param("fechaHasta") String fechaHasta) {
		return ResponseEntity.ok(service.detalle(fechaDesde, fechaHasta));
	}

	/**
	 * Por cuenta (efectivo, banco, Mercado Pago): con cuanto arranco el periodo, cuanto se movio y
	 * con cuanto deberia terminar. A diferencia del resumen, el saldo final no depende del rango
	 * elegido: es lo que deberia haber ese dia, y es lo que se compara con lo que se cuenta.
	 */
	@GetMapping(value = "/caja/saldos")
	public ResponseEntity<SaldosCajaDTO> saldos(@Param("fechaDesde") String fechaDesde,
			@Param("fechaHasta") String fechaHasta) {
		LocalDate desde = parsear(fechaDesde);
		LocalDate hasta = parsear(fechaHasta);
		if (desde.isAfter(hasta)) {
			throw new BadRequestException("La fecha desde es posterior a la fecha hasta");
		}
		SaldoCajaService.SaldoInicial inicial = saldoService.saldoAlInicioDe(desde);
		Map<String, Double> movimientos = saldoService.movimientos(desde, hasta);
		List<SaldoCuentaDTO> cuentas = new ArrayList<>();
		for (String cuenta : SaldoCajaService.CUENTAS) {
			cuentas.add(new SaldoCuentaDTO(cuenta, inicial == null ? null : inicial.saldos.get(cuenta),
					movimientos.get(cuenta), null));
		}
		return ResponseEntity.ok(new SaldosCajaDTO(inicial == null ? null : inicial.cierreBase, cuentas,
				saldoService.sinCuenta(desde, hasta)));
	}

	private LocalDate parsear(String fecha) {
		if (fecha == null || fecha.trim().isEmpty()) {
			throw new BadRequestException("Faltan las fechas del periodo");
		}
		try {
			return LocalDate.parse(fecha.trim());
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: '" + fecha + "'. Formato esperado yyyy-MM-dd");
		}
	}

	@GetMapping(value = "/caja/{id}")
	public ResponseEntity<MovimientoCaja> getById(@PathVariable Integer id) {
		return ResponseEntity.ok(service.findById(id));
	}

	@PostMapping(value = "/caja", consumes = {"application/json"})
	public ResponseEntity<MovimientoCaja> create(@RequestBody MovimientoCajaRequestDTO movimiento) {
		return new ResponseEntity<>(service.create(movimiento), HttpStatus.CREATED);
	}

	@DeleteMapping(value = "/caja/{id}")
	public ResponseEntity<Void> delete(@PathVariable Integer id) {
		service.delete(id);
		return ResponseEntity.noContent().build();
	}
}
