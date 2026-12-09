package com.librosmario.pedidos.service;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.Gasto;
import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.repository.GastoRepository;

@Service
public class GastoService {

	private static final Logger logger = LogManager.getLogger(GastoService.class);

	@Autowired
	GastoRepository repository;

	public List<Gasto> buscar(String fechaDesde, String fechaHasta, String categoria) {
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
		String termino = categoria == null || categoria.trim().isEmpty() ? null : categoria.trim();
		return repository.buscar(desde, hasta, termino);
	}

	public Gasto findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Gasto", "id", id));
	}

	/**
	 * Todo gasto que entra por aca es manual: un facturaId que venga en el cuerpo se descarta,
	 * porque es lo que lo sacaria de Caja (solo FacturaService.marcarPagada lo pone).
	 */
	public Gasto create(Gasto gasto) {
		gasto.setFacturaId(null);
		validar(gasto, false);
		return repository.save(gasto);
	}

	public Gasto update(Integer id, Gasto detalles) {
		Gasto gasto = findById(id);
		boolean deFactura = gasto.getFacturaId() != null;
		validar(detalles, deFactura);

		gasto.setFecha(detalles.getFecha());
		gasto.setCategoria(detalles.getCategoria());
		gasto.setMonto(detalles.getMonto());
		gasto.setDetalle(detalles.getDetalle());
		gasto.setRecurrente(detalles.isRecurrente());
		// El gasto de una factura nunca toma medio propio: ya sale de Caja por la factura.
		gasto.setMedioPago(deFactura ? null : detalles.getMedioPago());

		return repository.save(gasto);
	}

	public void delete(Integer id) {
		Gasto gasto = findById(id);
		repository.delete(gasto);
	}

	/**
	 * La categoria es un desplegable cerrado en la pantalla, no texto libre: validarla aca
	 * atrapa un valor que llego mal formado antes de que ensucie los reportes por categoria.
	 */
	private void validar(Gasto gasto, boolean deFactura) {
		if (gasto.getFecha() == null) {
			throw new BadRequestException("Falta la fecha del gasto");
		}
		if (gasto.getMonto() == null || gasto.getMonto() <= 0) {
			throw new BadRequestException("El monto tiene que ser mayor a cero");
		}
		if (gasto.getCategoria() == null || !Gasto.CATEGORIAS.contains(gasto.getCategoria())) {
			throw new BadRequestException("Categoria invalida: " + gasto.getCategoria());
		}
		// Sin medio el gasto no descuenta de ninguna cuenta en Caja: por eso es obligatorio, salvo
		// en el de una factura, que ya sale de Caja con el medio con que se pago la factura.
		if (!deFactura && (gasto.getMedioPago() == null || !MedioPago.VALORES.contains(gasto.getMedioPago()))) {
			throw new BadRequestException(gasto.getMedioPago() == null
					? "Falta el medio de pago del gasto (de donde salio la plata)"
					: "Medio de pago invalido: " + gasto.getMedioPago());
		}
	}
}
