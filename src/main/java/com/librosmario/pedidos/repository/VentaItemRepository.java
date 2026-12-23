package com.librosmario.pedidos.repository;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.VentaItem;

@RepositoryRestResource(exported = false)
public interface VentaItemRepository extends JpaRepository<VentaItem, Integer> {

	/**
	 * Lo vendido de una cuenta de proveedor que todavia no se le asigno a ninguna factura: la
	 * lista que se le pasa a la distribuidora cuando llega el momento de facturar.
	 *
	 * Sin limite de fecha: una venta vieja sin facturar tiene que seguir apareciendo hasta que se
	 * asigne, no desaparecer porque quedo afuera de un rango.
	 */
	@Query("SELECT i FROM VentaItem i JOIN i.venta v"
			+ " WHERE i.cuentaProveedor IS NOT NULL AND i.factura IS NULL"
			+ "   AND (:cuentaProveedorId IS NULL OR i.cuentaProveedor.id = :cuentaProveedorId)"
			+ " ORDER BY v.fecha ASC")
	List<VentaItem> pendientesDeFacturar(@Param("cuentaProveedorId") Integer cuentaProveedorId);

	/** Para validar al asignar: todos los items tienen que existir, estar sin factura y ser de esa cuenta. */
	List<VentaItem> findByIdIn(List<Integer> ids);

	/** Para no poder borrar una factura que ya tiene libros asignados. */
	boolean existsByFacturaId(Integer facturaId);

	/** Lo vendido hasta ese momento que la distribuidora todavia no habia facturado (o lo facturo despues). */
	@Query("SELECT i FROM VentaItem i JOIN i.venta v LEFT JOIN i.factura f"
			+ " WHERE i.cuentaProveedor IS NOT NULL AND v.fecha <= :vendidoHasta"
			+ "   AND (f IS NULL OR f.fecha > :hasta)")
	List<VentaItem> sinFacturarHasta(@Param("vendidoHasta") LocalDateTime vendidoHasta, @Param("hasta") Date hasta);

	/** Lo ya asignado a cada factura ([facturaId, monto]), con la misma cuenta que VentaItem.getMontoAFacturar. */
	@Query("SELECT i.factura.id, sum(coalesce(i.cantidad, 0) * coalesce(i.precio, 0D)"
			+ " * (100D - coalesce(i.margenPct, 0D)) / 100D)"
			+ " FROM VentaItem i WHERE i.factura.id IN :facturaIds GROUP BY i.factura.id")
	List<Object[]> montoAsignadoPorFactura(@Param("facturaIds") List<Integer> facturaIds);

	/** Margen ganado por venta de proveedor en el mes, para el resultado mensual. Se reconoce al vender. */
	@Query("SELECT i FROM VentaItem i JOIN i.venta v"
			+ " WHERE i.cuentaProveedor IS NOT NULL AND v.fecha >= :desde AND v.fecha <= :hasta")
	List<VentaItem> deProveedorEnRango(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
