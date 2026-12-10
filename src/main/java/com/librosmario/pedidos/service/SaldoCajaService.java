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

import com.librosmario.pedidos.entity.CierreCaja;
import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.payload.ResumenCajaDTO;
import com.librosmario.pedidos.repository.CierreCajaRepository;
import com.librosmario.pedidos.repository.GastoRepository;
import com.librosmario.pedidos.repository.VentaRepository;

/**
 * Cuanta plata deberia haber en cada cuenta en un momento dado. La pantalla Caja suma movimientos
 * dentro de un periodo, y eso cambia con el rango; para controlar hace falta un saldo:
 *
 *   saldo al inicio + lo que entro - lo que salio = saldo al final
 *
 * El punto de partida es siempre lo que se conto en el ultimo cierre de caja guardado (el saldo
 * real al final de ese mes): no hay saldo inicial cargado aparte. Para el primer mes alcanza con
 * guardar el cierre del mes anterior.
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
	VentaRepository ventaRepository;

	@Autowired
	GastoRepository gastoRepository;

	/** El saldo de cada cuenta al empezar un dia, y de que cierre sale. */
	public static final class SaldoInicial {
		/** yyyy-MM del cierre del que parte. */
		public final String cierreBase;
		public final Map<String, Double> saldos;

		SaldoInicial(String cierreBase, Map<String, Double> saldos) {
			this.cierreBase = cierreBase;
			this.saldos = saldos;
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
	 * El saldo de cada cuenta al empezar el dia (antes de cualquier movimiento de ese dia): lo
	 * contado en el ultimo cierre de un mes anterior, mas lo que se movio desde el dia siguiente a
	 * ese cierre hasta el dia anterior. Null si nunca se guardo un cierre antes: sin punto de
	 * partida no hay saldo, solo movimientos.
	 */
	public SaldoInicial saldoAlInicioDe(LocalDate dia) {
		CierreCaja cierre = cierreRepository.findFirstByMesLessThanOrderByMesDesc(aFecha(dia.withDayOfMonth(1)))
				.orElse(null);
		if (cierre == null) {
			return null;
		}
		YearMonth mesCierre = YearMonth.from(cierre.getMes().toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
		Map<String, Double> saldos = movimientos(mesCierre.plusMonths(1).atDay(1), dia.minusDays(1));
		saldos.merge(CUENTA_EFECTIVO, nz(cierre.getEfectivo()), Double::sum);
		saldos.merge(CUENTA_BANCO, nz(cierre.getBanco()), Double::sum);
		saldos.merge(CUENTA_MERCADOPAGO, nz(cierre.getMercadopago()), Double::sum);
		saldos.replaceAll((cuenta, valor) -> redondear(valor));
		return new SaldoInicial(mesCierre.toString(), saldos);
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
