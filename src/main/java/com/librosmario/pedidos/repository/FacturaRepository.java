package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.Factura;

@RepositoryRestResource(exported = false)
public interface FacturaRepository extends JpaRepository<Factura, Integer> {

	@Query("SELECT f FROM Factura f JOIN f.cuentaProveedor c JOIN c.distribuidora d"
			+ " WHERE (:cuentaProveedorId IS NULL OR c.id = :cuentaProveedorId)"
			+ " ORDER BY f.fecha DESC")
	List<Factura> buscar(@Param("cuentaProveedorId") Integer cuentaProveedorId);

	/**
	 * Lo que efectivamente se pago a proveedores en el periodo, para el cierre de caja: es plata
	 * que salio de caja, asi que importa cuando se pago (fa_fecha_pago) y no cuando se emitio la
	 * factura.
	 */
	@Query("SELECT coalesce(sum(f.monto), 0D) FROM Factura f"
			+ " WHERE f.pagada = true AND f.fechaPago >= :desde AND f.fechaPago <= :hasta")
	Double totalPagadoEnRango(@Param("desde") Date desde, @Param("hasta") Date hasta);
}
