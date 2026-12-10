package com.librosmario.pedidos.repository;


import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;
import org.springframework.data.rest.core.annotation.RestResource;
import org.springframework.web.bind.annotation.CrossOrigin;

import com.librosmario.pedidos.entity.Pedido;
import com.librosmario.pedidos.entity.projections.PedidoProjection;

@RepositoryRestResource(path="pedidos",excerptProjection=PedidoProjection.class)
@CrossOrigin(origins = "*")
public interface PedidoRepository extends JpaRepository<Pedido, Integer>,JpaSpecificationExecutor<Pedido> {


	@Query("SELECT DISTINCT p FROM " + 
			 "Pedido p INNER JOIN p.pedidoItems b WHERE b.libro LIKE CONCAT('%',:libro,'%')")
	List<Pedido> findPedidosConLibro(@Param("libro") String libro);
	

	List<Pedido> findByClienteNombreContainsAllIgnoreCase(@Param("cliente") String cliente);
	
	@Query("SELECT DISTINCT p FROM " + 
		   "Pedido p INNER JOIN p.pedidoItems b "
		 + "WHERE p.cliente.nombre LIKE CONCAT('%',:cliente,'%') AND b.libro LIKE CONCAT('%',:libro,'%')")
	List<Pedido> findByClienteAndLibro(@Param("libro") String libro,@Param("cliente") String cliente);
	
	Boolean existsByClienteId(Integer clienteId);

	/**
	 * Lo cobrado en señas por un medio de pago, para el resumen de Caja. Los pedidos anteriores a
	 * V28 no tienen medio y quedan afuera: Caja nunca los habia contado.
	 */
	@RestResource(exported = false)
	@Query("SELECT coalesce(sum(p.senia), 0D) FROM Pedido p"
			+ " WHERE p.medioPago = :medioPago AND p.senia > 0 AND p.fecha >= :desde AND p.fecha <= :hasta")
	Double totalSeniaPorMedio(@Param("medioPago") String medioPago, @Param("desde") LocalDateTime desde,
			@Param("hasta") LocalDateTime hasta);

	/** Todas las señas cobradas en el rango (con medio), para el cierre de caja. */
	@RestResource(exported = false)
	@Query("SELECT coalesce(sum(p.senia), 0D) FROM Pedido p"
			+ " WHERE p.medioPago IS NOT NULL AND p.senia > 0 AND p.fecha >= :desde AND p.fecha <= :hasta")
	Double totalSenias(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/** Las señas del periodo una por una, para el detalle de Caja. */
	@RestResource(exported = false)
	@Query("SELECT p FROM Pedido p WHERE p.medioPago IS NOT NULL AND p.senia > 0"
			+ " AND p.fecha >= :desde AND p.fecha <= :hasta ORDER BY p.fecha DESC")
	List<Pedido> buscarSeniasEnRango(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/**
	 * Pedidos con seña desde una fecha que todavia no se retiraron con una venta, para elegirlos al
	 * vender. Cliente e items en la misma consulta: la pantalla muestra los titulos de cada uno, y
	 * traerlos de a uno eran cientos de consultas. Los mas nuevos primero.
	 */
	@RestResource(exported = false)
	@Query("SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.cliente LEFT JOIN FETCH p.pedidoItems"
			+ " WHERE p.senia > 0 AND p.fecha >= :desde"
			+ " AND (:clienteId IS NULL OR p.cliente.id = :clienteId)"
			+ " AND NOT EXISTS (SELECT 1 FROM Venta v WHERE v.pedidoId = p.id)"
			+ " ORDER BY p.fecha DESC")
	List<Pedido> buscarConSeniaSinRetirar(@Param("clienteId") Integer clienteId, @Param("desde") LocalDateTime desde);
	
}

