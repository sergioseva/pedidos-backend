package com.librosmario.pedidos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.entity.Distribuidora;
import com.librosmario.pedidos.exception.ResourceNotFoundException;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
public class DistribuidoraServiceTest {

	@Autowired
	DistribuidoraService service;

	@Test
	public void shouldFindAll() {
		List<Distribuidora> distribuidoras = service.findAll(null);
		assertThat(distribuidoras).hasSizeGreaterThanOrEqualTo(2);
	}

	/** Para el desplegable de distribuidora al crear una Cuenta de Proveedor. */
	@Test
	@Transactional
	public void shouldExcludeCompraEnFirmeWhenAsked() {
		Distribuidora compraEnFirme = new Distribuidora();
		compraEnFirme.setDescripcion("Barco de Papel");
		compraEnFirme.setCompraEnFirme(true);
		service.create(compraEnFirme);

		List<Distribuidora> todas = service.findAll(null);
		List<Distribuidora> sinCompraEnFirme = service.findAll(true);

		assertThat(todas).anyMatch(d -> d.getDescripcion().equals("Barco de Papel"));
		assertThat(sinCompraEnFirme).noneMatch(d -> d.getDescripcion().equals("Barco de Papel"));
	}

	@Test
	public void shouldFindById() {
		Distribuidora distribuidora = service.findById(1);
		assertThat(distribuidora).isNotNull();
		assertThat(distribuidora.getDescripcion()).isEqualTo("Distribuidora test");
	}

	@Test
	public void shouldThrowWhenNotFound() {
		assertThrows(ResourceNotFoundException.class, () -> service.findById(999));
	}

	@Test
	@Transactional
	public void shouldCreateDistribuidora() {
		Distribuidora d = new Distribuidora();
		d.setDescripcion("Nueva Distribuidora");
		d.setNroCuenta("12345");

		Distribuidora created = service.create(d);
		assertThat(created.getId()).isGreaterThan(0);
		assertThat(created.getDescripcion()).isEqualTo("Nueva Distribuidora");
		assertThat(created.getNroCuenta()).isEqualTo("12345");
	}

	@Test
	@Transactional
	public void shouldUpdateDistribuidora() {
		Distribuidora details = new Distribuidora();
		details.setDescripcion("Updated Descripcion");
		details.setNroCuenta("99999");

		Distribuidora updated = service.update(1, details);
		assertThat(updated.getDescripcion()).isEqualTo("Updated Descripcion");
		assertThat(updated.getNroCuenta()).isEqualTo("99999");
	}

	/**
	 * Mismo tipo de bug que ya paso con Comercio.cm_comision (ver CLAUDE.md): un campo nuevo que
	 * el service no copia en update() se guarda bien al crear pero se pierde en cuanto se edita.
	 */
	@Test
	@Transactional
	public void shouldCopyCompraEnFirmeOnUpdate() {
		Distribuidora d = new Distribuidora();
		d.setDescripcion("Barco de Papel");
		d.setCompraEnFirme(true);
		Distribuidora created = service.create(d);

		Distribuidora details = new Distribuidora();
		details.setDescripcion("Barco de Papel");
		details.setCompraEnFirme(false);
		Distribuidora updated = service.update(created.getId(), details);

		assertThat(updated.isCompraEnFirme()).isFalse();
	}

	@Test
	@Transactional
	public void shouldDeleteDistribuidora() {
		Distribuidora d = new Distribuidora();
		d.setDescripcion("To Delete");
		Distribuidora created = service.create(d);

		service.delete(created.getId());
		assertThrows(ResourceNotFoundException.class, () -> service.findById(created.getId()));
	}

	@Test
	public void shouldFindByAny() {
		List<Distribuidora> result = service.findByAny("test");
		assertThat(result).isNotEmpty();
	}
}
