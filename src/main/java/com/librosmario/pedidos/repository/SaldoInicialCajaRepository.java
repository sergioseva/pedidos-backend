package com.librosmario.pedidos.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.SaldoInicialCaja;

@RepositoryRestResource(exported = false)
public interface SaldoInicialCajaRepository extends JpaRepository<SaldoInicialCaja, Integer> {

	Optional<SaldoInicialCaja> findByFecha(LocalDate fecha);

	/** El saldo inicial mas reciente cargado hasta ese dia inclusive. */
	Optional<SaldoInicialCaja> findFirstByFechaLessThanEqualOrderByFechaDesc(LocalDate fecha);

	List<SaldoInicialCaja> findAllByOrderByFechaDesc();
}
