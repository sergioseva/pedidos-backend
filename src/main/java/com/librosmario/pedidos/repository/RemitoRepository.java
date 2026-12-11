package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.Remito;

@RepositoryRestResource(exported = false)
public interface RemitoRepository extends JpaRepository<Remito, Integer>, JpaSpecificationExecutor<Remito> {

	/** El remito bloqueado para registrar un pago: ver LiquidacionConsignacionService.pagarRemito. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT r FROM Remito r WHERE r.re_remito_k = :id")
	Optional<Remito> findParaCobrar(@Param("id") Integer id);


	/**
	 * Remitos de un tipo dentro de un rango de fechas, con sus items ya traidos: lo usa el
	 * resultado del mes para sumar `getNetoAPagar()`, que necesita los items cargados. El LEFT
	 * JOIN FETCH evita N+1 al recorrerlos despues en java; DISTINCT evita que un remito con
	 * varios items salga repetido una vez por item.
	 *
	 * Fecha de ACA es re_fecha (cuando se vendio), no cuando se cobro: el resultado del mes
	 * reconoce la venta al momento de liquidar, no al momento de cobrar. El cierre de caja usa
	 * en cambio ReciboRepository.totalCobradoPorTipo, por rc_fecha -- esa es la plata que
	 * efectivamente entro o salio de la caja.
	 */
	@Query("SELECT DISTINCT r FROM Remito r LEFT JOIN FETCH r.items"
			+ " WHERE r.re_tipo = :tipo AND r.re_fecha >= :desde AND r.re_fecha <= :hasta")
	List<Remito> buscarPorTipoYFecha(@Param("tipo") String tipo, @Param("desde") Date desde, @Param("hasta") Date hasta);
}
