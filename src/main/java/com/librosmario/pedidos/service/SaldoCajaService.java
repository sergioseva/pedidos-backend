package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.payload.ResumenCajaDTO;
import com.librosmario.pedidos.repository.CierreCajaRepository;
import com.librosmario.pedidos.repository.GastoRepository;
import com.librosmario.pedidos.repository.SaldoInicialCajaRepository;
import com.librosmario.pedidos.repository.VentaRepository;

/**
 * Cuanta plata deberia haber en cada cuenta en un momento dado. La pantalla Caja suma movimientos
 * dentro de un periodo, y eso cambia con el rango; para controlar hace falta un saldo:
 *
 *   saldo al inicio + lo que entro - lo que salio = saldo al final
 *
 * El punto de partida es siempre algo contado de verdad: el ultimo cierre de caja guardado (el
 * saldo real al final de ese mes) o un saldo inicial cargado en una fecha (SaldoInicialCaja), el
 * mas reciente de los dos. Sin ninguno no hay saldo, solo movimientos.
 *
 * Las cuentas no son los medios de pago: las tarjetas se acreditan en BBVA, asi que credito,
 * debito y transferencia BBVA son la misma cuenta "Banco". Los dolares son plata aparte (no entran
 * por ventas ni salen por gastos), asi que no tienen saldo calculado.
 *
 * Los movimientos salen de {@link CajaService#resumen}, la misma cuenta que muestra la pantalla
 * Caja: asi Caja y Cierre de Caja no pueden dar numeros distintos para el mismo periodo.
 */
@Service
public class SaldoCajaService {

	public static final String CUENTA_EFECTIVO = "EFECTIVO";
	public static final String CUENTA_BANCO = "BANCO";
	public static final String CUENTA_MERCADOPAGO = "MERCADOPAGO";
	public static final List<String> CUENTAS = List.of(CUENTA_EFECTIVO, CUENTA_BANCO, CUENTA_MERCADOPAGO);

	@Autowired
	CajaService cajaService;

	@Autowired
	CierreCajaRepository cierreRepository;

	@Autowired
	SaldoInicialCajaRepository saldoInicialRepository;

	@Autowired
	VentaRepository ventaRepository;

	@Autowired
	GastoRepository gastoRepository;

	/**
	 * Un periodo visto por cuenta. Si el punto de partida cae dentro del periodo (un saldo inicial
	 * cargado a mitad de mes), `desde` es esa fecha y los movimientos cuentan desde ahi: lo de antes
	 * no se puede comparar con nada. Sin punto de partida, inicial y final son null y los
	 * movimientos son los del periodo entero.
	 */
	public static final class Saldos {
		/** yyyy-MM del cierre del que parte, o null. */
		public final String cierreBase;
		/** Fecha del saldo inicial del que parte, o null. */
		public final LocalDate saldoInicialFecha;
		/** Desde cuando cuentan los movimientos (el inicio del periodo, o el punto de partida). */
		public final LocalDate desde;
		public final Map<String, Double> inicial;
		public final Map<String, Double> movimientos;
		public final Map<String, Double> saldoFinal;

		Saldos(String cierreBase, LocalDate saldoInicialFecha, LocalDate desde, Map<String, Double> inicial,
				Map<String, Double> movimientos, Map<String, Double> saldoFinal) {
			this.cierreBase = cierreBase;
			this.saldoInicialFecha = saldoInicialFecha;
			this.desde = desde;
			this.inicial = inicial;
			this.movimientos = movimientos;
			this.saldoFinal = saldoFinal;
		}
	}

	/** Un punto de partida: lo que habia en cada cuenta al empezar `fecha`, contado de verdad. */
	private static final class Ancla {
		final LocalDate fecha;
		final Map<String, Double> saldos;
		final String cierreBase;
		final LocalDate saldoInicialFecha;

		Ancla(LocalDate fecha, Map<String, Double> saldos, String cierreBase, LocalDate saldoInicialFecha) {
			this.fecha = fecha;
			this.saldos = saldos;
			this.cierreBase = cierreBase;
			this.saldoInicialFecha = saldoInicialFecha;
		}
	}

	public static String cuentaDe(String medioPago) {
		switch (medioPago) {
			case MedioPago.EFECTIVO:
				return CUENTA_EFECTIVO;
			case MedioPago.TRANSFERENCIA_MERCADOPAGO:
				return CUENTA_MERCADOPAGO;
			case MedioPago.TARJETA_CREDITO:
			case MedioPago.TARJETA_DEBITO:
			case MedioPago.TRANSFERENCIA_BBVA:
				return CUENTA_BANCO;
			default:
				throw new IllegalArgumentException("Medio de pago sin cuenta: " + medioPago);
		}
	}

	/** Lo que entro menos lo que salio de cada cuenta entre dos dias inclusive (ceros si desde > hasta). */
	public Map<String, Double> movimientos(LocalDate desde, LocalDate hasta) {
		Map<String, Double> resultado = ceros();
		if (desde.isAfter(hasta)) {
			return resultado;
		}
		for (ResumenCajaDTO r : cajaService.resumen(desde.toString(), hasta.toString())) {
			resultado.merge(cuentaDe(r.getMedioPago()), r.getTotal(), Double::sum);
		}
		resultado.replaceAll((cuenta, valor) -> redondear(valor));
		return resultado;
	}

	/**
	 * Lo que hay en cada cuenta al empezar y al terminar un periodo, y lo que se movio en el medio.
	 * Ver {@link Saldos}.
	 */
	public Saldos saldos(LocalDate desde, LocalDate hasta) {
		Ancla ancla = ultimaAncla(hasta);
		if (ancla == null) {
			return new Saldos(null, null, desde, null, movimientos(desde, hasta), null);
		}
		LocalDate inicio;
		Map<String, Double> inicial;
		if (ancla.fecha.isAfter(desde)) {
			inicio = ancla.fecha;
			inicial = new LinkedHashMap<>(ancla.saldos);
		} else {
			inicio = desde;
			inicial = movimientos(ancla.fecha, desde.minusDays(1));
			for (String cuenta : CUENTAS) {
				inicial.merge(cuenta, ancla.saldos.get(cuenta), Double::sum);
			}
		}
		inicial.replaceAll((cuenta, valor) -> redondear(valor));
		Map<String, Double> movs = movimientos(inicio, hasta);
		Map<String, Double> saldoFinal = new LinkedHashMap<>();
		for (String cuenta : CUENTAS) {
			saldoFinal.put(cuenta, redondear(inicial.get(cuenta) + movs.get(cuenta)));
		}
		return new Saldos(ancla.cierreBase, ancla.saldoInicialFecha, inicio, inicial, movs, saldoFinal);
	}

	/**
	 * El punto de partida mas reciente que no pase de `hasta`: el cierre de un mes anterior (vale
	 * desde el primer dia del mes siguiente) o un saldo inicial cargado en una fecha. Si caen el
	 * mismo dia gana el cierre: es lo contado a fin de mes.
	 */
	private Ancla ultimaAncla(LocalDate hasta) {
		Ancla porCierre = cierreRepository.findFirstByMesLessThanOrderByMesDesc(aFecha(hasta.withDayOfMonth(1)))
				.map(c -> {
					YearMonth mes = YearMonth.from(c.getMes().toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
					return new Ancla(mes.plusMonths(1).atDay(1),
							cuentas(c.getEfectivo(), c.getBanco(), c.getMercadopago()), mes.toString(), null);
				}).orElse(null);
		Ancla porSaldoInicial = saldoInicialRepository.findFirstByFechaLessThanEqualOrderByFechaDesc(hasta)
				.map(si -> new Ancla(si.getFecha(), cuentas(si.getEfectivo(), si.getBanco(), si.getMercadopago()),
						null, si.getFecha()))
				.orElse(null);
		if (porCierre == null) {
			return porSaldoInicial;
		}
		if (porSaldoInicial == null) {
			return porCierre;
		}
		return porSaldoInicial.fecha.isAfter(porCierre.fecha) ? porSaldoInicial : porCierre;
	}

	private Map<String, Double> cuentas(Double efectivo, Double banco, Double mercadopago) {
		Map<String, Double> m = new LinkedHashMap<>();
		m.put(CUENTA_EFECTIVO, nz(efectivo));
		m.put(CUENTA_BANCO, nz(banco));
		m.put(CUENTA_MERCADOPAGO, nz(mercadopago));
		return m;
	}

	/**
	 * Lo que se movio en el periodo sin medio de pago (ventas y gastos cargados antes de que se
	 * pidiera): existe, pero no se puede asignar a ninguna cuenta. Neto, con signo: ventas suman,
	 * gastos restan. Las señas sin medio no cuentan, igual que en Caja.
	 */
	public double sinCuenta(LocalDate desde, LocalDate hasta) {
		double ventas = nz(ventaRepository.totalSinMedio(desde.atStartOfDay(), hasta.atTime(LocalTime.MAX)));
		double gastos = nz(gastoRepository.totalManualSinMedio(aFecha(desde),
				Date.from(LocalDateTime.of(hasta, LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant())));
		return redondear(ventas - gastos);
	}

	private Map<String, Double> ceros() {
		Map<String, Double> m = new LinkedHashMap<>();
		for (String cuenta : CUENTAS) {
			m.put(cuenta, 0d);
		}
		return m;
	}

	private Date aFecha(LocalDate fecha) {
		return Date.from(fecha.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	private double nz(Double valor) {
		return valor == null ? 0d : valor;
	}

	private double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}
}
