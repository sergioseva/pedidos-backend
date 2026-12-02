package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.MovimientoCaja;

@RepositoryRestResource(exported = false)
public interface MovimientoCajaRepository extends JpaRepository<MovimientoCaja, Integer> {

	/** Filtros opcionales, igual que en GastoRepository.buscar: rango de fechas y/o un medio puntual. */
	@Query("SELECT m FROM MovimientoCaja m"
			+ " WHERE (:desde IS NULL OR m.fecha >= :desde)"
			+ "   AND (:hasta IS NULL OR m.fecha <= :hasta)"
			+ "   AND (:medioPago IS NULL OR m.medioPago = :medioPago)"
			+ " ORDER BY m.fecha DESC")
	List<MovimientoCaja> buscar(@Param("desde") Date desde, @Param("hasta") Date hasta,
			@Param("medioPago") String medioPago);

	/** Lo cargado a mano por un medio de pago puntual, para el resumen de Caja. */
	@Query("SELECT coalesce(sum(m.monto), 0D) FROM MovimientoCaja m"
			+ " WHERE m.medioPago = :medioPago AND m.fecha >= :desde AND m.fecha <= :hasta")
	Double totalPorMedio(@Param("medioPago") String medioPago, @Param("desde") Date desde, @Param("hasta") Date hasta);
}
