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
	 * consulta -- sumando tanto lo vendido de mostrador (VentaItem) como lo vendido por un
	 * comercio en consignacion (RemitoItem de un remito VENTA_CONSIGNACION).
	 *
	 * Cada fuente va en su propia subconsulta correlacionada, no en un JOIN: unir las dos tablas
	 * a la misma cuenta en un solo FROM multiplicaria las filas (una por cada combinacion
	 * VentaItem x RemitoItem) e inflaria las sumas. Sin JOIN no hace falta GROUP BY tampoco: cada
	 * fila de CuentaProveedor ya es unica.
	 *
	 * El ultimo valor son las facturas sin pagar menos las notas de credito, salvo las aplicadas a
	 * una factura ya pagada: esas ya se descontaron de aquel pago. Es la misma cuenta que
	 * PosicionService.facturasPendientes y que "Deuda total" en Facturas: cambiar las tres juntas.
	 */
	@Query("SELECT new com.librosmario.pedidos.payload.ResumenCuentaProveedorDTO("
			+ "  c.id, d.descripcion, c.titular, c.margen,"
			+ "  coalesce((SELECT sum(i.cantidad * i.precio) FROM VentaItem i"
			+ "            WHERE i.cuentaProveedor = c AND i.factura IS NULL), 0D)"
			+ "  + coalesce((SELECT sum(ri.ri_cantidad * coalesce(ri.ri_precio_actual, ri.ri_precio)) FROM RemitoItem ri"
			+ "              WHERE ri.cuentaProveedor = c AND ri.factura IS NULL"
			+ "                AND ri.ri_remito_re.re_tipo = 'VENTA_CONSIGNACION'), 0D),"
			+ "  coalesce((SELECT sum(i.cantidad * i.precio * (100 - coalesce(i.margenPct, 0)) / 100) FROM VentaItem i"
			+ "            WHERE i.cuentaProveedor = c AND i.factura IS NULL), 0D)"
			+ "  + coalesce((SELECT sum(ri.ri_cantidad * coalesce(ri.ri_precio_actual, ri.ri_precio) * (100 - coalesce(ri.margenPct, 0)) / 100) FROM RemitoItem ri"
			+ "              WHERE ri.cuentaProveedor = c AND ri.factura IS NULL"
			+ "                AND ri.ri_remito_re.re_tipo = 'VENTA_CONSIGNACION'), 0D),"
			+ "  coalesce((SELECT sum(f.monto) FROM Factura f"
			+ "            WHERE f.cuentaProveedor = c AND f.notaCredito = false AND f.pagada = false), 0D)"
			+ "  - coalesce((SELECT sum(nc.monto) FROM Factura nc"
			+ "              WHERE nc.cuentaProveedor = c AND nc.notaCredito = true"
			+ "                AND (nc.aplicadaAFacturaId IS NULL OR EXISTS (SELECT p.id FROM Factura p"
			+ "                     WHERE p.id = nc.aplicadaAFacturaId AND p.pagada = false))), 0D))"
			+ " FROM CuentaProveedor c"
			+ " JOIN c.distribuidora d"
			+ " ORDER BY d.descripcion ASC, c.titular ASC")
	List<ResumenCuentaProveedorDTO> resumenPendienteDeFacturar();
}
