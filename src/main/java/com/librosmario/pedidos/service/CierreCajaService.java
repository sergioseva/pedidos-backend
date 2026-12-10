package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.CierreCaja;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.CierreCajaDTO;
import com.librosmario.pedidos.payload.CierreCajaRequestDTO;
import com.librosmario.pedidos.payload.SaldoCuentaDTO;
import com.librosmario.pedidos.repository.CierreCajaRepository;

/**
 * Cierre de caja mensual: lo unico que se guarda es lo que Natalia contó. Lo que el sistema
 * calcula que deberia haber (`saldoTeorico`) se recalcula siempre, nunca se persiste.
 *
 * Lo calculado sale de SaldoCajaService: lo contado en el cierre anterior mas lo que se movio en
 * cada cuenta durante el mes, con la misma cuenta que la pantalla Caja. Eso usa `rc_fecha` (cuando
 * se cobro de verdad) para consignacion y la fecha de pago de las facturas: el cierre es plata
 * real, no resultado contable (eso es ResultadoMensualService).
 */
@Service
public class CierreCajaService {

	@Autowired
	CierreCajaRepository repository;

	@Autowired
	SaldoCajaService saldoService;

	public CierreCajaDTO obtener(String mes) {
		YearMonth mesElegido = parsearMes(mes);
		LocalDate primerDia = mesElegido.atDay(1);
		LocalDate ultimoDia = mesElegido.atEndOfMonth();

		CierreCaja existente = repository.findByMes(aFecha(primerDia)).orElse(null);
		SaldoCajaService.Saldos saldos = saldoService.saldos(primerDia, ultimoDia);

		List<SaldoCuentaDTO> cuentas = new ArrayList<>();
		for (String cuenta : SaldoCajaService.CUENTAS) {
			cuentas.add(new SaldoCuentaDTO(cuenta, saldos.inicial == null ? null : saldos.inicial.get(cuenta),
					saldos.movimientos.get(cuenta), saldos.saldoFinal == null ? null : saldos.saldoFinal.get(cuenta),
					contado(existente, cuenta)));
		}
		double sinCuenta = saldoService.sinCuenta(saldos.desde, ultimoDia);
		String inicial = saldos.saldoInicialFecha == null ? null : saldos.saldoInicialFecha.toString();

		if (existente == null) {
			return new CierreCajaDTO(mesElegido.toString(), null, null, null, null, null, false, saldos.cierreBase,
					inicial, saldos.desde.toString(), cuentas, sinCuenta);
		}
		return new CierreCajaDTO(mesElegido.toString(), existente.getEfectivo(), existente.getBanco(),
				existente.getMercadopago(), existente.getDolares(), existente.getObservaciones(), true,
				saldos.cierreBase, inicial, saldos.desde.toString(), cuentas, sinCuenta);
	}

	private Double contado(CierreCaja cierre, String cuenta) {
		if (cierre == null) {
			return null;
		}
		switch (cuenta) {
			case SaldoCajaService.CUENTA_EFECTIVO:
				return cierre.getEfectivo();
			case SaldoCajaService.CUENTA_BANCO:
				return cierre.getBanco();
			default:
				return cierre.getMercadopago();
		}
	}

	@Transactional
	public CierreCajaDTO guardar(CierreCajaRequestDTO datos) {
		YearMonth mesElegido = parsearMes(datos.getMes());
		Date primerDia = aFecha(mesElegido.atDay(1));

		CierreCaja cierre = repository.findByMes(primerDia).orElseGet(CierreCaja::new);
		cierre.setMes(primerDia);
		cierre.setEfectivo(datos.getEfectivo());
		cierre.setBanco(datos.getBanco());
		cierre.setMercadopago(datos.getMercadopago());
		cierre.setDolares(datos.getDolares());
		cierre.setObservaciones(datos.getObservaciones());
		cierre.setFechaRegistro(new Date());
		repository.save(cierre);

		return obtener(mesElegido.toString());
	}

	private YearMonth parsearMes(String mes) {
		if (mes == null || mes.trim().isEmpty()) {
			throw new BadRequestException("Falta el mes");
		}
		try {
			return YearMonth.from(LocalDate.parse(mes.length() == 7 ? mes + "-01" : mes));
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Mes invalido: '" + mes + "'. Formato esperado yyyy-MM o yyyy-MM-dd");
		}
	}

	private Date aFecha(LocalDate fecha) {
		return Date.from(fecha.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private Date aFechaFinDelDia(LocalDate fecha) {
		return Date.from(LocalDateTime.of(fecha, LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant());
	}

	private double nz(Double valor) {
		return valor == null ? 0d : valor;
	}

	private double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}
}
