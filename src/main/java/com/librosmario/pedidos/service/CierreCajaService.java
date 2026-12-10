package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.CierreCaja;
import com.librosmario.pedidos.entity.MovimientoSocio;
import com.librosmario.pedidos.entity.Remito;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.CierreCajaDTO;
import com.librosmario.pedidos.payload.CierreCajaRequestDTO;
import com.librosmario.pedidos.repository.CierreCajaRepository;
import com.librosmario.pedidos.repository.FacturaRepository;
import com.librosmario.pedidos.repository.GastoRepository;
import com.librosmario.pedidos.repository.MovimientoSocioRepository;
import com.librosmario.pedidos.repository.ReciboRepository;
import com.librosmario.pedidos.repository.PedidoRepository;
import com.librosmario.pedidos.repository.VentaRepository;

/**
 * Cierre de caja mensual: lo unico que se guarda es lo que Natalia contó. Lo que el sistema
 * calcula que deberia haber (`saldoTeorico`) se recalcula siempre, nunca se persiste.
 *
 * A diferencia de ResultadoMensualService, esto usa `rc_fecha` (cuando se cobró o se pagó de
 * verdad) para los movimientos de consignación, no `re_fecha` (cuando se liquidó la cuenta): el
 * cierre de caja es plata real, no resultado contable, y una venta liquidada pero todavía impaga
 * no movió un peso de la caja.
 */
@Service
public class CierreCajaService {

	@Autowired
	CierreCajaRepository repository;

	@Autowired
	VentaRepository ventaRepository;

	@Autowired
	ReciboRepository reciboRepository;

	@Autowired
	GastoRepository gastoRepository;

	@Autowired
	MovimientoSocioRepository movimientoSocioRepository;

	@Autowired
	FacturaRepository facturaRepository;

	@Autowired
	PedidoRepository pedidoRepository;

	public CierreCajaDTO obtener(String mes) {
		YearMonth mesElegido = parsearMes(mes);
		LocalDate primerDia = mesElegido.atDay(1);
		LocalDate ultimoDia = mesElegido.atEndOfMonth();
		Date desde = aFecha(primerDia);
		Date hasta = aFechaFinDelDia(ultimoDia);

		double saldoTeorico = calcularSaldoTeorico(primerDia, ultimoDia, desde, hasta);

		CierreCaja existente = repository.findByMes(desde).orElse(null);
		if (existente == null) {
			return new CierreCajaDTO(mesElegido.toString(), null, null, null, null, null, false, saldoTeorico);
		}
		return new CierreCajaDTO(mesElegido.toString(), existente.getEfectivo(), existente.getBanco(),
				existente.getMercadopago(), existente.getDolares(), existente.getObservaciones(), true, saldoTeorico);
	}

	private double calcularSaldoTeorico(LocalDate primerDia, LocalDate ultimoDia, Date desde, Date hasta) {
		// A diferencia de ResultadoMensualService, aca es el ticket completo (ve_total) y no solo
		// lo de stock propio: lo que paga el cliente en el momento es plata real en la caja sin
		// importar de que cuenta sea el libro. Lo que se le debe a la distribuidora es una salida
		// de caja distinta y posterior, el dia que se paga la factura (pagadoProveedores).
		// La seña de un pedido entra a la caja el dia del pedido, no el dia que se retira: por eso
		// se suma por su cuenta y se le descuenta a la venta que lo retira (si no, contaria dos veces).
		LocalDateTime inicio = primerDia.atStartOfDay();
		LocalDateTime fin = ultimoDia.atTime(LocalTime.MAX);
		double ventasMostrador = redondear(nz(ventaRepository.totalVendido(inicio, fin))
				- nz(ventaRepository.totalSeniaDescontada(inicio, fin))
				+ nz(pedidoRepository.totalSenias(inicio, fin)));

		double cobradoComercios = redondear(nz(reciboRepository.totalCobradoPorTipo(
				Remito.TIPO_VENTA_CONSIGNACION, desde, hasta)));

		// Facturas de proveedor: importa cuando se pagaron de verdad (fa_fecha_pago), no cuando
		// llegaron ni cuando se vendieron los libros que cubren -- es la misma plata-real-en-caja
		// que ya aplica `rc_fecha` en cobradoComercios.
		double pagadoProveedores = redondear(nz(facturaRepository.totalPagadoEnRango(desde, hasta)));

		double gastos = redondear(gastoRepository.buscar(desde, hasta, null).stream()
				.mapToDouble(g -> nz(g.getMonto())).sum());

		// Ya viene con el signo puesto: un retiro resta, un aporte suma. Compensacion y pago por
		// cuenta de otro socio no mueven la caja del negocio (ver la nota de clase de
		// MovimientoSocio), asi que se dejan afuera a proposito.
		double ajusteSocios = redondear(movimientoSocioRepository.buscar(desde, hasta, null).stream()
				.filter(m -> MovimientoSocio.TIPO_RETIRO.equals(m.getTipo()) || MovimientoSocio.TIPO_APORTE.equals(m.getTipo()))
				.mapToDouble(m -> nz(m.getMonto())).sum());

		return redondear(ventasMostrador + cobradoComercios - gastos + ajusteSocios - pagadoProveedores);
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
