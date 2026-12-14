package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.Gasto;

@RepositoryRestResource(exported = false)
public interface GastoRepository extends JpaRepository<Gasto, Integer> {

	/**
	 * Todos los filtros son opcionales, igual que en RemitoItemRepository.estadoCuentaConsignacion:
	 * la pantalla de gastos siempre pide un rango de mes, y a veces ademas una categoria.
	 *
	 * El ORDER BY va escrito en el JPQL y no como un Sort de Spring Data: el campo se llama
	 * `fecha` en la entidad (sin guion bajo), pero como la columna es `ga_fecha`, un Sort comun
	 * por nombre de propiedad funciona bien aca -- el problema documentado en RemitoSpecifications
	 * es con campos cuyo nombre DE PROPIEDAD JAVA lleva guion bajo (re_fecha), no con esta entidad.
	 * Se deja explicito de todas formas para no depender de esa distincion en el futuro.
	 */
	@Query("SELECT g FROM Gasto g"
			+ " WHERE (:desde IS NULL OR g.fecha >= :desde)"
			+ "   AND (:hasta IS NULL OR g.fecha <= :hasta)"
			+ "   AND (:categoria IS NULL OR g.categoria = :categoria)"
			+ " ORDER BY g.fecha DESC")
	List<Gasto> buscar(@Param("desde") Date desde, @Param("hasta") Date hasta, @Param("categoria") String categoria);

	/**
	 * Lo gastado por un medio puntual, para el resumen de Caja. Los gastos de una factura quedan
	 * afuera: ese pago ya se cuenta en la columna de facturas pagadas (ver Gasto.facturaId).
	 */
	@Query("SELECT coalesce(sum(g.monto), 0D) FROM Gasto g"
			+ " WHERE g.medioPago = :medioPago AND g.facturaId IS NULL"
			+ "   AND g.fecha >= :desde AND g.fecha <= :hasta")
	Double totalPorMedio(@Param("medioPago") String medioPago, @Param("desde") Date desde, @Param("hasta") Date hasta);

	/**
	 * Los gastos cargados a mano del periodo, para el detalle de Caja: incluye los que no tienen
	 * medio (anteriores a que se pidiera), para que la pantalla pueda avisar que no descuentan de
	 * ninguna cuenta. Los de una factura no, por lo mismo que en {@link #totalPorMedio}.
	 */
	@Query("SELECT g FROM Gasto g"
			+ " WHERE g.facturaId IS NULL AND g.fecha >= :desde AND g.fecha <= :hasta"
			+ " ORDER BY g.fecha DESC")
	List<Gasto> buscarManualesEnRango(@Param("desde") Date desde, @Param("hasta") Date hasta);

	/** Gastos cargados a mano sin medio (anteriores a V26): no descuentan de ninguna cuenta. */
	@Query("SELECT coalesce(sum(g.monto), 0D) FROM Gasto g"
			+ " WHERE g.facturaId IS NULL AND g.medioPago IS NULL AND g.fecha >= :desde AND g.fecha <= :hasta")
	Double totalManualSinMedio(@Param("desde") Date desde, @Param("hasta") Date hasta);

	/** El gasto de mercaderia que genero el pago de una factura de COMPRA, si ya se pago. */
	Optional<Gasto> findFirstByFacturaId(Integer facturaId);
}
