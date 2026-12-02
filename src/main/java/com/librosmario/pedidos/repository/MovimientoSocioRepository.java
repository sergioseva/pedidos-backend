package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.MovimientoSocio;
import com.librosmario.pedidos.payload.SaldoSocioDTO;

@RepositoryRestResource(exported = false)
public interface MovimientoSocioRepository extends JpaRepository<MovimientoSocio, Integer> {

	/** Filtros opcionales, igual que en GastoRepository.buscar: rango de fechas y/o un socio puntual. */
	@Query("SELECT m FROM MovimientoSocio m"
			+ " WHERE (:desde IS NULL OR m.fecha >= :desde)"
			+ "   AND (:hasta IS NULL OR m.fecha <= :hasta)"
			+ "   AND (:socio IS NULL OR m.socio = :socio)"
			+ " ORDER BY m.fecha DESC")
	List<MovimientoSocio> buscar(@Param("desde") Date desde, @Param("hasta") Date hasta, @Param("socio") String socio);

	/**
	 * El saldo de cada socio que tiene al menos un movimiento. Un socio sin movimientos no
	 * aparece aca -- a diferencia del resumen de comercios o cuentas de proveedor, no hay una
	 * tabla de socios de la que hacer LEFT JOIN, asi que el servicio completa los que faltan
	 * con saldo cero antes de mostrarlos.
	 */
	@Query("SELECT new com.librosmario.pedidos.payload.SaldoSocioDTO(m.socio, SUM(m.monto))"
			+ " FROM MovimientoSocio m GROUP BY m.socio ORDER BY m.socio ASC")
	List<SaldoSocioDTO> saldos();
}
