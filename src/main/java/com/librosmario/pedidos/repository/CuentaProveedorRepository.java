package com.librosmario.pedidos.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.payload.ResumenCuentaProveedorDTO;

@RepositoryRestResource(exported = false)
public interface CuentaProveedorRepository extends JpaRepository<CuentaProveedor, Integer> {

	@Query("SELECT c FROM CuentaProveedor c JOIN c.distribuidora d ORDER BY d.descripcion ASC, c.titular ASC")
	List<CuentaProveedor> findAllOrdenadas();

	/**
	 * Para que una distribuidora no termine con dos cuentas iguales (mismo titular, o las dos sin
	 * titular -- "cuenta compartida"). titular puede ser null, y "= :titular" en SQL nunca da true
	 * contra NULL, de ahi el OR explicito.
	 */
	@Query("SELECT c FROM CuentaProveedor c WHERE c.distribuidora.id = :distribuidoraId"
			+ " AND ((:titular IS NULL AND c.titular IS NULL) OR c.titular = :titular)")
	List<CuentaProveedor> buscarPorDistribuidoraYTitular(@Param("distribuidoraId") Integer distribuidoraId,
			@Param("titular") String titular);

	/**
	 * Todas las cuentas de proveedor con lo que tienen hoy pendiente de facturar, en una sola
	 * consulta.
	 *
	 * El LEFT JOIN es lo que hace que aparezcan tambien las que no tienen ninguna venta pendiente:
	 * si no, una cuenta recien creada desapareceria del desplegable y no se la podria elegir al
	 * vender.
	 */
	@Query("SELECT new com.librosmario.pedidos.payload.ResumenCuentaProveedorDTO("
			+ "  c.id, d.descripcion, c.titular, c.margen,"
			+ "  coalesce(sum(i.cantidad * i.precio), 0D),"
			+ "  coalesce(sum(i.cantidad * i.precio * (100 - coalesce(i.margenPct, 0)) / 100), 0D))"
			+ " FROM CuentaProveedor c"
			+ " JOIN c.distribuidora d"
			+ " LEFT JOIN VentaItem i ON i.cuentaProveedor = c AND i.factura IS NULL"
			+ " GROUP BY c.id, d.descripcion, c.titular, c.margen"
			+ " ORDER BY d.descripcion ASC, c.titular ASC")
	List<ResumenCuentaProveedorDTO> resumenPendienteDeFacturar();
}
