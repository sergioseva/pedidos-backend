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

	public Gasto create(Gasto gasto) {
		validar(gasto);
		return repository.save(gasto);
	}

	public Gasto update(Integer id, Gasto detalles) {
		Gasto gasto = findById(id);
		validar(detalles);

		gasto.setFecha(detalles.getFecha());
		gasto.setCategoria(detalles.getCategoria());
		gasto.setMonto(detalles.getMonto());
		gasto.setDetalle(detalles.getDetalle());
		gasto.setRecurrente(detalles.isRecurrente());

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
	private void validar(Gasto gasto) {
		if (gasto.getFecha() == null) {
			throw new BadRequestException("Falta la fecha del gasto");
		}
		if (gasto.getMonto() == null || gasto.getMonto() <= 0) {
			throw new BadRequestException("El monto tiene que ser mayor a cero");
		}
		if (gasto.getCategoria() == null || !Gasto.CATEGORIAS.contains(gasto.getCategoria())) {
			throw new BadRequestException("Categoria invalida: " + gasto.getCategoria());
		}
	}
}
