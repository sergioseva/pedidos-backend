package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.CierreCaja;

@RepositoryRestResource(exported = false)
public interface CierreCajaRepository extends JpaRepository<CierreCaja, Integer> {

	Optional<CierreCaja> findByMes(Date mes);
}
