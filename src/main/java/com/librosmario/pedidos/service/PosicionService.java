package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.CierreCaja;
import com.librosmario.pedidos.entity.Factura;
import com.librosmario.pedidos.entity.RemitoItem;
import com.librosmario.pedidos.entity.VentaItem;
import com.librosmario.pedidos.payload.PosicionDTO;
import com.librosmario.pedidos.payload.SaldoCuentaDTO;
import com.librosmario.pedidos.payload.SaldoSocioDTO;
import com.librosmario.pedidos.repository.CierreCajaRepository;
import com.librosmario.pedidos.repository.FacturaRepository;
import com.librosmario.pedidos.repository.RemitoItemRepository;
import com.librosmario.pedidos.repository.VentaItemRepository;

/**
 * La cuenta que la libreria hacia a mano para saber como esta parada:
 *
 *   caja total     = efectivo + banco + Mercado Pago + lo que tienen los socios
 *   ganancia total = caja total - facturas pendientes de pago - vendido sin facturar
 *
 * Lo vendido de un proveedor que todavia no facturo se debe igual que una factura: la plata de esa
 * venta ya esta en la caja. Deja de contarse ahi cuando se le asigna su factura.
 *
 * Las cuentas salen de SaldoCajaService (caja inicial mas movimientos), que ya resta las facturas
 * pagadas y los retiros de socios. Por eso lo de los socios se suma una sola vez: un retiro saco
 * la plata de la caja, pero sigue siendo del negocio hasta que la devuelvan.
 *
 * Todo al terminar el mes pedido, tambien las facturas: una pagada despues seguia pendiente.
 */
@Service
public class PosicionService {

	@Autowired
	SaldoCajaService saldoService;

	@Autowired
	MovimientoSocioService socioService;

	@Autowired
	FacturaRepository facturaRepository;

	@Autowired
	CierreCajaRepository cierreRepository;

	@Autowired
	VentaItemRepository ventaItemRepository;

	@Autowired
	RemitoItemRepository remitoItemRepository;

	public PosicionDTO alTerminar(YearMonth mes) {
		LocalDate ultimoDia = mes.atEndOfMonth();
		Date hasta = Date.from(LocalDateTime.of(ultimoDia, LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant());

		SaldoCajaService.Saldos saldos = saldoService.saldos(mes.atDay(1), ultimoDia);
		boolean conPuntoDePartida = saldos.saldoFinal != null;
		List<SaldoCuentaDTO> cuentas = new ArrayList<>();
		for (String cuenta : SaldoCajaService.CUENTAS) {
			cuentas.add(new SaldoCuentaDTO(cuenta, conPuntoDePartida ? saldos.inicial.get(cuenta) : null,
					saldos.movimientos.get(cuenta), conPuntoDePartida ? saldos.saldoFinal.get(cuenta) : null, null));
		}

		List<SaldoSocioDTO> socios = socioService.saldosHasta(hasta);
		double facturasPendientes = facturasPendientes(hasta);
		double sinFacturar = sinFacturar(ultimoDia, hasta);

		Double cajaTotal = null;
		Double gananciaTotal = null;
		if (conPuntoDePartida) {
			cajaTotal = redondear(saldos.saldoFinal.values().stream().mapToDouble(Double::doubleValue).sum()
					- socios.stream().mapToDouble(SaldoSocioDTO::getSaldo).sum());
			gananciaTotal = redondear(cajaTotal - facturasPendientes - sinFacturar);
		}

		CierreCaja cierre = cierreRepository.findFirstByMesLessThanOrderByMesDesc(
				Date.from(mes.plusMonths(1).atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant())).orElse(null);
		boolean conDolares = cierre != null && cierre.getDolares() != null;

		return new PosicionDTO(cuentas, saldos.desde.toString(), conPuntoDePartida, socios,
				conDolares ? cierre.getDolares() : null,
				conDolares ? YearMonth.from(cierre.getMes().toInstant().atZone(ZoneId.systemDefault())).toString() : null,
				cajaTotal, facturasPendientes, sinFacturar, gananciaTotal);
	}

	/**
	 * Lo que faltaba pagar ese dia, con la misma cuenta que "Deuda total" de Facturas: cada una
	 * menos sus notas de credito, y menos las notas que no se aplicaron a ninguna.
	 */
	private double facturasPendientes(Date hasta) {
		List<Factura> facturas = facturaRepository.buscar(null, null, null).stream()
				.filter(f -> f.getFecha() == null || !f.getFecha().after(hasta)).toList();
		Set<Integer> pendientes = new HashSet<>();
		double total = 0;
		for (Factura f : facturas) {
			boolean pagada = f.isPagada() && (f.getFechaPago() == null || !f.getFechaPago().after(hasta));
			if (!f.isNotaCredito() && !pagada) {
				pendientes.add(f.getId());
				total += nz(f.getMonto());
			}
		}
		for (Factura nota : facturas) {
			if (nota.isNotaCredito() && (nota.getAplicadaAFacturaId() == null
					|| pendientes.contains(nota.getAplicadaAFacturaId()))) {
				total -= nz(nota.getMonto());
			}
		}
		return redondear(total);
	}

	private double sinFacturar(LocalDate ultimoDia, Date hasta) {
		return redondear(ventaItemRepository.sinFacturarHasta(ultimoDia.atTime(LocalTime.MAX), hasta).stream()
				.mapToDouble(VentaItem::getMontoAFacturar).sum()
				+ remitoItemRepository.sinFacturarHasta(hasta).stream()
						.mapToDouble(RemitoItem::getMontoAFacturar).sum());
	}

	private double nz(Double valor) {
		return valor == null ? 0d : valor;
	}

	private double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}
}
