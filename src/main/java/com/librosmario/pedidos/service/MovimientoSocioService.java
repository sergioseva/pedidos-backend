package com.librosmario.pedidos.service;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.entity.MovimientoSocio;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.payload.MovimientoSocioRequestDTO;
import com.librosmario.pedidos.payload.SaldoSocioDTO;
import com.librosmario.pedidos.repository.MovimientoSocioRepository;

@Service
public class MovimientoSocioService {

	private static final Logger logger = LogManager.getLogger(MovimientoSocioService.class);

	@Autowired
	MovimientoSocioRepository repository;

	public List<MovimientoSocio> buscar(String fechaDesde, String fechaHasta, String socio) {
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
		Date desde = null;
		Date hasta = null;
		try {
			if (fechaDesde != null && !fechaDesde.isEmpty()) {
				desde = sdf.parse(fechaDesde);
			}
			if (fechaHasta != null && !fechaHasta.isEmpty()) {
				hasta = sdf.parse(fechaHasta);
			}
		} catch (ParseException e) {
			logger.error("Error parsing date", e);
		}
		String termino = socio == null || socio.trim().isEmpty() ? null : socio.trim();
		return repository.buscar(desde, hasta, termino);
	}

	/** Todos los socios conocidos, tengan o no movimientos: uno en cero tiene que poder elegirse igual. */
	public List<SaldoSocioDTO> saldos() {
		return completar(repository.saldos());
	}

	/** Igual que {@link #saldos}, pero como estaban al terminar un dia. */
	public List<SaldoSocioDTO> saldosHasta(Date hasta) {
		return completar(repository.saldosHasta(hasta));
	}

	private List<SaldoSocioDTO> completar(List<SaldoSocioDTO> calculados) {
		Set<String> conMovimientos = new HashSet<>();
		List<SaldoSocioDTO> resultado = new ArrayList<>(calculados);
		calculados.forEach(s -> conMovimientos.add(s.getSocio()));
		MovimientoSocio.SOCIOS.stream()
				.filter(s -> !conMovimientos.contains(s))
				.forEach(s -> resultado.add(new SaldoSocioDTO(s, 0d)));
		resultado.sort((a, b) -> a.getSocio().compareTo(b.getSocio()));
		return resultado;
	}

	public MovimientoSocio findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("MovimientoSocio", "id", id));
	}

	/**
	 * El operador siempre carga un monto positivo (cuanto retiro, cuanto aporto); el signo con el
	 * que queda guardado lo decide el tipo, no quien lo tipea.
	 */
	public MovimientoSocio create(MovimientoSocioRequestDTO dto) {
		MovimientoSocio movimiento = new MovimientoSocio();
		movimiento.setFecha(parseFecha(dto.getFecha()));
		movimiento.setSocio(dto.getSocio());
		movimiento.setTipo(dto.getTipo());
		movimiento.setMonto(dto.getMonto());
		movimiento.setDetalle(dto.getDetalle());
		movimiento.setContraparte(dto.getContraparte());
		// Solo retiro y aporte mueven la caja del negocio; en los otros dos tipos el medio de pago
		// no significa nada y se descarta, lo haya mandado o no la pantalla.
		movimiento.setMedioPago(esMovimientoDeCaja(dto.getTipo()) ? dto.getMedioPago() : null);

		validar(movimiento);
		double magnitud = Math.abs(movimiento.getMonto());
		movimiento.setMonto(MovimientoSocio.TIPO_RETIRO.equals(movimiento.getTipo()) ? -magnitud : magnitud);
		return repository.save(movimiento);
	}

	private boolean esMovimientoDeCaja(String tipo) {
		return MovimientoSocio.TIPO_RETIRO.equals(tipo) || MovimientoSocio.TIPO_APORTE.equals(tipo);
	}

	private Date parseFecha(String fecha) {
		if (fecha == null || fecha.trim().isEmpty()) {
			return null;
		}
		try {
			return java.sql.Date.valueOf(LocalDate.parse(fecha.trim()));
		} catch (DateTimeParseException e) {
			throw new BadRequestException("Fecha invalida: " + fecha);
		}
	}

	/**
	 * Sin UPDATE a proposito: ver la nota de clase de MovimientoSocio. Un movimiento mal cargado
	 * se borra y se vuelve a cargar.
	 */
	public void delete(Integer id) {
		MovimientoSocio movimiento = findById(id);
		repository.delete(movimiento);
	}

	private void validar(MovimientoSocio movimiento) {
		if (movimiento.getFecha() == null) {
			throw new BadRequestException("Falta la fecha del movimiento");
		}
		if (movimiento.getSocio() == null || !MovimientoSocio.SOCIOS.contains(movimiento.getSocio())) {
			throw new BadRequestException("Socio invalido: " + movimiento.getSocio());
		}
		if (movimiento.getTipo() == null || !MovimientoSocio.TIPOS.contains(movimiento.getTipo())) {
			throw new BadRequestException("Tipo invalido: " + movimiento.getTipo());
		}
		if (movimiento.getMonto() == null || movimiento.getMonto() <= 0) {
			throw new BadRequestException("El monto tiene que ser mayor a cero");
		}
		if (esMovimientoDeCaja(movimiento.getTipo())
				&& (movimiento.getMedioPago() == null || !MedioPago.VALORES.contains(movimiento.getMedioPago()))) {
			throw new BadRequestException("Medio de pago invalido: " + movimiento.getMedioPago());
		}
	}
}
