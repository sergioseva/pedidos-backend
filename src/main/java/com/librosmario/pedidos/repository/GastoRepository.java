package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;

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
}
