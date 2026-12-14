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

	/**
	 * LEFT JOIN a proposito, no navegacion directa (f.cuentaProveedor.distribuidora.id): esta
	 * ultima genera un INNER JOIN implicito que excluiria de CUALQUIER busqueda -- incluida la
	 * de "traer todo", sin filtros -- a toda factura con cuentaProveedor nulo, sin importar el
	 * "OR ... IS NULL" de al lado. Eso paso de verdad: una factura de COMPRA cargada con el
	 * modelo viejo (antes de esta unificacion, por distribuidoraId en vez de cuentaProveedorId)
	 * quedo con cuentaProveedor nulo, y desaparecio de los listados en produccion.
	 *
	 * distribuidoraId filtra por la distribuidora de la cuenta de proveedor (no hay un FK propio
	 * a Distribuidora): una misma distribuidora puede tener mas de una cuenta segun el titular
	 * (Librum-Sergio, Librum-Natalia), y este filtro trae las facturas de cualquiera de ellas.
	 */
	@Query("SELECT f FROM Factura f LEFT JOIN f.cuentaProveedor cp LEFT JOIN cp.distribuidora d"
			+ " WHERE (:tipo IS NULL OR f.tipo = :tipo)"
			+ "   AND (:cuentaProveedorId IS NULL OR cp.id = :cuentaProveedorId)"
			+ "   AND (:distribuidoraId IS NULL OR d.id = :distribuidoraId)"
			+ " ORDER BY f.pagada ASC, f.vencimiento ASC")
	List<Factura> buscar(@Param("tipo") String tipo, @Param("cuentaProveedorId") Integer cuentaProveedorId,
			@Param("distribuidoraId") Integer distribuidoraId);

	/**
	 * Lo que efectivamente se pago de facturas de CONSIGNACION en el periodo, para el cierre de
	 * caja: es plata que salio de caja, asi que importa cuando se pago (fa_fecha_pago) y no
	 * cuando se emitio la factura. Acotado a CONSIGNACION a proposito: una factura de COMPRA ya
	 * genera su propio Gasto al pagarla (ver FacturaService.marcarPagada), y ese Gasto ya entra
	 * en el cierre de caja por su cuenta -- sumar aca tambien su monto lo contaria dos veces.
	 */
	@Query("SELECT coalesce(sum(f.monto), 0D) FROM Factura f"
			+ " WHERE f.pagada = true AND f.tipo = 'CONSIGNACION' AND f.fechaPago >= :desde AND f.fechaPago <= :hasta")
	Double totalPagadoEnRango(@Param("desde") Date desde, @Param("hasta") Date hasta);

	/**
	 * Lo pagado por medio de pago en el periodo, para la columna "Facturas" del resumen de Caja:
	 * a diferencia de {@link #totalPagadoEnRango}, aca cuentan los dos tipos -- a la caja por
	 * medio de pago le importa que salio plata y por donde, no si ademas generó un Gasto.
	 */
	@Query("SELECT coalesce(sum(f.monto), 0D) FROM Factura f"
			+ " WHERE f.pagada = true AND f.medioPago = :medioPago AND f.fechaPago >= :desde AND f.fechaPago <= :hasta")
	Double totalPagadoPorMedio(@Param("medioPago") String medioPago, @Param("desde") Date desde, @Param("hasta") Date hasta);

	/**
	 * Las notas de credito descontadas de facturas pagadas por ese medio en el periodo: se restan
	 * de {@link #totalPagadoPorMedio}, porque por ese medio salio el monto menos la nota.
	 */
	@Query("SELECT coalesce(sum(nc.monto), 0D) FROM Factura nc, Factura f"
			+ " WHERE nc.notaCredito = true AND nc.aplicadaAFacturaId = f.id"
			+ "   AND f.pagada = true AND f.medioPago = :medioPago AND f.fechaPago >= :desde AND f.fechaPago <= :hasta")
	Double totalNotasCreditoPorMedio(@Param("medioPago") String medioPago, @Param("desde") Date desde,
			@Param("hasta") Date hasta);

	/** Las notas de credito aplicadas a cualquiera de esas facturas. */
	@Query("SELECT nc FROM Factura nc WHERE nc.notaCredito = true AND nc.aplicadaAFacturaId IN :ids")
	List<Factura> notasCreditoAplicadasA(@Param("ids") List<Integer> ids);

	/** Las facturas pagadas del periodo, para el detalle de Caja: el resumen agrupa, esto lista una por una. */
	@Query("SELECT f FROM Factura f"
			+ " WHERE f.pagada = true AND f.fechaPago >= :desde AND f.fechaPago <= :hasta"
			+ " ORDER BY f.fechaPago DESC")
	List<Factura> buscarPagadasEnRango(@Param("desde") Date desde, @Param("hasta") Date hasta);
}
