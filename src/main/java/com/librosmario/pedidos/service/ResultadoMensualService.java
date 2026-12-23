package com.librosmario.pedidos.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.Remito;
import com.librosmario.pedidos.entity.VentaItem;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.ResultadoMensualDTO;
import com.librosmario.pedidos.repository.GastoRepository;
import com.librosmario.pedidos.repository.RemitoRepository;
import com.librosmario.pedidos.repository.VentaItemRepository;
import com.librosmario.pedidos.repository.VentaRepository;

/**
 * El resultado (ganancia) de un mes. Reemplaza la hoja "ganancia" y el truco de la "caja
 * inicial": en vez de reservar plata que en realidad ya se tiene, cada ingrediente se suma solo
 * a partir de lo que ya esta cargado en el sistema.
 */
@Service
public class ResultadoMensualService {

	@Autowired
	VentaRepository ventaRepository;

	@Autowired
	RemitoRepository remitoRepository;

	@Autowired
	VentaItemRepository ventaItemRepository;

	@Autowired
	GastoRepository gastoRepository;

	@Autowired
	PosicionService posicionService;

	public ResultadoMensualDTO calcular(String mes) {
		YearMonth mesElegido = parsearMes(mes);
		LocalDate primerDia = mesElegido.atDay(1);
		LocalDate ultimoDia = mesElegido.atEndOfMonth();

		// Las lineas no traen el descuento del ticket: sale entero de nuestro bolsillo (al proveedor
		// se le paga lo mismo), asi que se resta de lo vendido de mostrador.
		double ventasMostrador = redondear(nz(ventaRepository.totalVendidoMostrador(
				primerDia.atStartOfDay(), ultimoDia.atTime(LocalTime.MAX)))
				- nz(ventaRepository.totalDescuentos(primerDia.atStartOfDay(), ultimoDia.atTime(LocalTime.MAX))));

		Date desde = aFecha(primerDia);
		Date hasta = aFechaFinDelDia(ultimoDia);

		List<Remito> ventasComercio = remitoRepository.buscarPorTipoYFecha(
				Remito.TIPO_VENTA_CONSIGNACION, desde, hasta);
		double ingresoComercio = redondear(ventasComercio.stream()
				.mapToDouble(Remito::getNetoAPagar).sum());

		List<VentaItem> itemsProveedor = ventaItemRepository.deProveedorEnRango(
				primerDia.atStartOfDay(), ultimoDia.atTime(LocalTime.MAX));
		double margenProveedor = redondear(itemsProveedor.stream()
				.mapToDouble(VentaItem::getGanancia).sum());

		double gastos = redondear(gastoRepository.buscar(desde, hasta, null).stream()
				.mapToDouble(g -> nz(g.getMonto())).sum());

		return new ResultadoMensualDTO(mesElegido.toString(), ventasMostrador, ingresoComercio,
				margenProveedor, gastos, posicionService.alTerminar(mesElegido));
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
