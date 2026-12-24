package com.librosmario.pedidos.service;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.Factura;
import com.librosmario.pedidos.entity.Gasto;
import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.entity.MovimientoCaja;
import com.librosmario.pedidos.entity.MovimientoSocio;
import com.librosmario.pedidos.entity.Pedido;
import com.librosmario.pedidos.entity.Recibo;
import com.librosmario.pedidos.entity.Venta;
import com.librosmario.pedidos.entity.VentaPago;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.entity.Remito;
import com.librosmario.pedidos.payload.DetalleCajaDTO;
import com.librosmario.pedidos.payload.MovimientoCajaRequestDTO;
import com.librosmario.pedidos.payload.ResumenCajaDTO;
import com.librosmario.pedidos.repository.FacturaRepository;
import com.librosmario.pedidos.repository.GastoRepository;
import com.librosmario.pedidos.repository.MovimientoCajaRepository;
import com.librosmario.pedidos.repository.MovimientoSocioRepository;
import com.librosmario.pedidos.repository.PedidoRepository;
import com.librosmario.pedidos.repository.ReciboRepository;
import com.librosmario.pedidos.repository.VentaRepository;

/**
 * Caja: reemplaza la hoja de "caja" del Excel, donde se anotaba a mano cada movimiento. Las
 * ventas de mostrador ya estan en el sistema y no se duplican aca -- su aporte a cada medio de
 * pago se calcula en el momento, igual que el resto de los totales derivados de este sistema
 * (saldo de consignacion, resultado del mes). Esta tabla es solo lo que no sale de otra parte:
 * depositos, retiros para el banco, ajustes. Los gastos tampoco se cargan aca: cada uno dice de
 * que medio salio y se resta solo. Las señas de pedido tampoco: entran por el medio que se eligio
 * al tomar el pedido, y la venta que lo retira descuenta esa seña para no contarla dos veces.
 */
@Service
public class CajaService {

	private static final Logger logger = LogManager.getLogger(CajaService.class);

	@Autowired
	MovimientoCajaRepository repository;

	@Autowired
	VentaRepository ventaRepository;

	@Autowired
	ReciboRepository reciboRepository;

	@Autowired
	MovimientoSocioRepository movimientoSocioRepository;

	@Autowired
	FacturaRepository facturaRepository;

	@Autowired
	GastoRepository gastoRepository;

	@Autowired
	PedidoRepository pedidoRepository;

	public List<MovimientoCaja> buscar(String fechaDesde, String fechaHasta, String medioPago) {
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
		Date desde = null;
		Date hasta = null;
		try {
			if (fechaDesde != null && !fechaDesde.isEmpty()) {
				desde = sdf.parse(fechaDesde);
			}
			if (fechaHasta != null && !fechaHasta.isEmpty()) {
				// Hasta el final del dia: los movimientos cargados en el dia tienen hora.
				hasta = Date.from(sdf.parse(fechaHasta).toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
						.atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant());
			}
		} catch (ParseException e) {
			logger.error("Error parsing date", e);
		}
		String termino = medioPago == null || medioPago.trim().isEmpty() ? null : medioPago.trim();
		return repository.buscar(desde, hasta, termino);
	}

	public MovimientoCaja findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("MovimientoCaja", "id", id));
	}

	/**
	 * El operador siempre carga un monto positivo (cuanto entro, cuanto salio); el signo con el
	 * que queda guardado lo decide el tipo, no quien lo tipea. Mismo patron que MovimientoSocio.
	 */
	public MovimientoCaja create(MovimientoCajaRequestDTO dto) {
		MovimientoCaja movimiento = new MovimientoCaja();
		movimiento.setFecha(parseFecha(dto.getFecha()));
		movimiento.setMedioPago(dto.getMedioPago());
		movimiento.setTipo(dto.getTipo());
		movimiento.setMonto(dto.getMonto());
		movimiento.setDetalle(dto.getDetalle());

		validar(movimiento);
		double magnitud = Math.abs(movimiento.getMonto());
		movimiento.setMonto(MovimientoCaja.TIPO_EGRESO.equals(movimiento.getTipo()) ? -magnitud : magnitud);
		MovimientoCaja guardado = repository.save(movimiento);
		logger.info("MovimientoCaja '{}' creado: {} {} por {}", guardado.getId(), guardado.getTipo(),
				guardado.getMedioPago(), guardado.getMonto());
		return guardado;
	}

	/**
	 * La pantalla manda solo el dia. Si es hoy, el movimiento se esta haciendo ahora y lleva esta
	 * hora, para que el detalle lo ordene entre las ventas; de otro dia no se sabe la hora y queda
	 * a las 00:00, en vez de inventarle la de la carga.
	 */
	private Date parseFecha(String fecha) {
		if (fecha == null || fecha.trim().isEmpty()) {
			return null;
		}
		try {
			LocalDate dia = LocalDate.parse(fecha.trim());
			LocalDateTime ahora = LocalDateTime.now();
			return aFechaHora(dia.equals(ahora.toLocalDate()) ? ahora : dia.atStartOfDay());
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: " + fecha);
		}
	}

	/** Sin UPDATE a proposito: ver la nota de clase de MovimientoCaja. */
	public void delete(Integer id) {
		MovimientoCaja movimiento = findById(id);
		repository.delete(movimiento);
	}

	private void validar(MovimientoCaja movimiento) {
		if (movimiento.getFecha() == null) {
			throw new BadRequestException("Falta la fecha del movimiento");
		}
		if (movimiento.getMedioPago() == null || !MedioPago.VALORES.contains(movimiento.getMedioPago())) {
			throw new BadRequestException("Medio de pago invalido: " + movimiento.getMedioPago());
		}
		if (!MovimientoCaja.TIPO_INGRESO.equals(movimiento.getTipo())
				&& !MovimientoCaja.TIPO_EGRESO.equals(movimiento.getTipo())) {
			throw new BadRequestException("Tipo invalido: " + movimiento.getTipo());
		}
		if (movimiento.getMonto() == null || movimiento.getMonto() <= 0) {
			throw new BadRequestException("El monto tiene que ser mayor a cero");
		}
	}

	/**
	 * Lo que entro y lo que salio por cada medio de pago en el periodo: ventas de mostrador
	 * (calculadas, nunca guardadas), cobros de comercios en consignacion (idem), retiros/aportes
	 * de socios, lo cargado a mano, facturas pagadas y gastos. fechaDesde y fechaHasta son obligatorios
	 * aca -- a diferencia de {@link #buscar}, que sin rango trae todo lo cargado -- porque un
	 * resumen sin periodo no significa nada.
	 */
	public List<ResumenCajaDTO> resumen(String fechaDesde, String fechaHasta) {
		Periodo periodo = parsearPeriodo(fechaDesde, fechaHasta);

		List<ResumenCajaDTO> resultado = new ArrayList<>();
		for (String medio : MedioPago.VALORES) {
			// Ya viene sin la seña de los pedidos que se retiraron: esa parte entra en la columna senias.
			double ventas = redondear(ventaRepository.totalPorMedioPago(medio, periodo.desdeVenta, periodo.hastaVenta));
			double senias = redondear(nz(pedidoRepository.totalSeniaPorMedio(medio, periodo.desdeVenta,
					periodo.hastaVenta)));
			double consignacion = redondear(nz(reciboRepository.totalCobradoPorTipoYMedio(
					Remito.TIPO_VENTA_CONSIGNACION, medio, periodo.desdeRecibo, periodo.hastaRecibo)));
			double socios = redondear(nz(movimientoSocioRepository.totalPorMedio(medio, periodo.desdeManual,
					periodo.hastaManual)));
			double manual = redondear(nz(repository.totalPorMedio(medio, periodo.desdeManual, periodo.hastaManual)));
			// Negativo a proposito: pagar una factura es plata que sale, sea de consignacion o de
			// compra en firme -- esta columna no distingue tipo, a diferencia de ResultadoMensual
			// y CierreCaja, que ya la cuentan cada uno por su lado (margen al vender / Gasto al pagar).
			// Menos las notas de credito descontadas de esos pagos: por ese medio salio la diferencia.
			double facturas = redondear(-nz(facturaRepository.totalPagadoPorMedio(medio, periodo.desdeManual,
					periodo.hastaManual)) + nz(facturaRepository.totalNotasCreditoPorMedio(medio,
					periodo.desdeManual, periodo.hastaManual)));
			// Negativo igual que facturas. ga_fecha es DATETIME, asi que va con los limites de dia
			// completo.
			double gastos = redondear(-nz(gastoRepository.totalPorMedio(medio, periodo.desdeRecibo,
					periodo.hastaRecibo)));
			resultado.add(new ResumenCajaDTO(medio, ventas, senias, consignacion, socios, manual, facturas, gastos,
					redondear(ventas + senias + consignacion + socios + manual + facturas + gastos)));
		}
		return resultado;
	}

	/**
	 * Los movimientos concretos que arman los totales del resumen, uno por uno: que venta, que
	 * cobro de consignacion, que carga manual. Mismo periodo que {@link #resumen}, ordenado por
	 * fecha descendente para que lo mas reciente quede arriba.
	 */
	public List<DetalleCajaDTO> detalle(String fechaDesde, String fechaHasta) {
		Periodo periodo = parsearPeriodo(fechaDesde, fechaHasta);

		List<DetalleCajaDTO> resultado = new ArrayList<>();
		for (Venta venta : ventaRepository.buscarEnRango(periodo.desdeVenta, periodo.hastaVenta)) {
			// Lo que entro con la venta, no el ticket: la seña del pedido ya entro el dia del pedido.
			double senia = nz(venta.getSenia());
			String descripcion = "Venta #" + venta.getId()
					+ (senia > 0 ? " (descuenta seña del pedido #" + venta.getPedidoId() + ")" : "");
			// Pago con varios medios: una fila por medio, cada una con su parte.
			String dividido = venta.getOtrosPagos().isEmpty() ? "" : " - pago dividido";
			resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_VENTA, aFechaHora(venta.getFecha()),
					venta.getMedioPago(), descripcion + dividido, venta.getMontoMedioPrincipal(), venta.getId()));
			for (VentaPago pago : venta.getOtrosPagos()) {
				resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_VENTA, aFechaHora(venta.getFecha()),
						pago.getMedioPago(), descripcion + dividido, redondear(nz(pago.getMonto())), venta.getId()));
			}
		}
		for (Pedido pedido : pedidoRepository.buscarSeniasEnRango(periodo.desdeVenta, periodo.hastaVenta)) {
			String cliente = pedido.getCliente() != null ? " - " + pedido.getCliente().getNombre() : "";
			resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_SENIA, aFechaHora(pedido.getFecha()),
					pedido.getMedioPago(), "Seña pedido #" + pedido.getId() + cliente, nz(pedido.getSenia()),
					pedido.getId()));
		}
		for (Recibo recibo : reciboRepository.buscarPorTipo(Remito.TIPO_VENTA_CONSIGNACION,
				periodo.desdeRecibo, periodo.hastaRecibo)) {
			String comercio = recibo.getRc_remito_re().getRe_comercio_cm().getDescripcion();
			resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_CONSIGNACION, recibo.getRc_fecha(),
					recibo.getRc_medio_pago(), "Cobro consignacion - " + comercio, nz(recibo.getRc_monto()),
					recibo.getRc_remito_re().getRe_remito_k()));
		}
		for (MovimientoSocio movimiento : movimientoSocioRepository.buscarDeCajaEnRango(
				periodo.desdeManual, periodo.hastaManual)) {
			String accion = MovimientoSocio.TIPO_RETIRO.equals(movimiento.getTipo()) ? "Retiro" : "Aporte";
			resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_SOCIO, movimiento.getFecha(),
					movimiento.getMedioPago(), accion + " - " + movimiento.getSocio(), nz(movimiento.getMonto()),
					movimiento.getId()));
		}
		for (MovimientoCaja movimiento : repository.buscar(periodo.desdeManual, periodo.hastaManual, null)) {
			resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_MANUAL, movimiento.getFecha(),
					movimiento.getMedioPago(), movimiento.getDetalle(), nz(movimiento.getMonto()),
					movimiento.getId()));
		}
		List<Factura> pagadas = facturaRepository.buscarPagadasEnRango(periodo.desdeManual, periodo.hastaManual);
		Map<Integer, List<Factura>> notasPorFactura = pagadas.isEmpty() ? Map.of()
				: facturaRepository.notasCreditoAplicadasA(pagadas.stream().map(Factura::getId).toList()).stream()
						.collect(Collectors.groupingBy(Factura::getAplicadaAFacturaId));
		for (Factura factura : pagadas) {
			// cuentaProveedor puede ser null en una factura de COMPRA cargada antes de esta
			// unificacion (con el modelo viejo, por distribuidoraId): esa referencia ya no existe.
			String destinatario = factura.getCuentaProveedor() != null
					? factura.getCuentaProveedor().getDistribuidora().getDescripcion() : "";
			// Lo que salio de verdad: el monto menos las notas de credito descontadas de este pago.
			List<Factura> notas = notasPorFactura.getOrDefault(factura.getId(), List.of());
			double descuento = notas.stream().mapToDouble(nc -> nz(nc.getMonto())).sum();
			if (factura.getMedioPago() == null) {
				// Saldada con notas de credito: no salio plata de ninguna cuenta.
				continue;
			}
			String descripcion = "Pago factura " + factura.getNumero() + " - " + destinatario
					+ (notas.isEmpty() ? "" : " (descuenta nota de credito "
							+ notas.stream().map(Factura::getNumero).collect(Collectors.joining(", ")) + ")");
			resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_FACTURA, factura.getFechaPago(),
					factura.getMedioPago(), descripcion, redondear(-(nz(factura.getMonto()) - descuento)),
					factura.getId()));
		}
		// medioPago null en los gastos anteriores a V26: van igual, para que la pantalla avise que
		// esos no descuentan de ninguna cuenta (el resumen no los suma en ningun medio).
		for (Gasto gasto : gastoRepository.buscarManualesEnRango(periodo.desdeRecibo, periodo.hastaRecibo)) {
			String descripcion = "Gasto " + gasto.getCategoria().toLowerCase()
					+ (gasto.getDetalle() != null && !gasto.getDetalle().isBlank() ? " - " + gasto.getDetalle() : "");
			resultado.add(new DetalleCajaDTO(DetalleCajaDTO.ORIGEN_GASTO, gasto.getFecha(),
					gasto.getMedioPago(), descripcion, -nz(gasto.getMonto()), gasto.getId()));
		}
		resultado.sort((a, b) -> b.getFecha().compareTo(a.getFecha()));
		return resultado;
	}

	/** Los limites del periodo en cada forma de fecha que necesita alguna de las tres fuentes. */
	private Periodo parsearPeriodo(String fechaDesde, String fechaHasta) {
		if (fechaDesde == null || fechaDesde.trim().isEmpty() || fechaHasta == null || fechaHasta.trim().isEmpty()) {
			throw new BadRequestException("Faltan las fechas del periodo");
		}
		LocalDate primerDia = parse(fechaDesde);
		LocalDate ultimoDia = parse(fechaHasta);
		Periodo periodo = new Periodo();
		periodo.desdeVenta = primerDia.atStartOfDay();
		periodo.hastaVenta = ultimoDia.atTime(LocalTime.MAX);
		// Dia completo tambien para socios, cargas a mano y facturas: las columnas son DATETIME, y
		// cortar en la medianoche del ultimo dia dejaba afuera lo que tuviera hora ese dia. Para un
		// resumen suelto era un detalle; para encadenar saldos (SaldoCajaService) cada movimiento
		// tiene que caer en exactamente un periodo, o se pierde de todos.
		periodo.desdeManual = Date.from(primerDia.atStartOfDay(ZoneId.systemDefault()).toInstant());
		periodo.hastaManual = Date.from(LocalDateTime.of(ultimoDia, LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant());
		// rc_fecha es un timestamp (cuando se cobro de verdad), no una fecha sola:
		// el limite de arriba de dia tiene que llegar hasta el final del dia, no quedarse a medianoche.
		periodo.desdeRecibo = Date.from(primerDia.atStartOfDay(ZoneId.systemDefault()).toInstant());
		periodo.hastaRecibo = Date.from(LocalDateTime.of(ultimoDia, LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant());
		return periodo;
	}

	/** Clase interna solo para no repetir seis parametros entre resumen() y detalle(). */
	private static final class Periodo {
		LocalDateTime desdeVenta;
		LocalDateTime hastaVenta;
		Date desdeManual;
		Date hastaManual;
		Date desdeRecibo;
		Date hastaRecibo;
	}

	private Date aFechaHora(LocalDateTime fecha) {
		return fecha == null ? null : Date.from(fecha.atZone(ZoneId.systemDefault()).toInstant());
	}

	private LocalDate parse(String fecha) {
		try {
			return LocalDate.parse(fecha);
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: '" + fecha + "'. Formato esperado yyyy-MM-dd");
		}
	}

	private double nz(Double valor) {
		return valor == null ? 0d : valor;
	}

	private double redondear(double valor) {
		return Math.round(valor * 100d) / 100d;
	}
}
