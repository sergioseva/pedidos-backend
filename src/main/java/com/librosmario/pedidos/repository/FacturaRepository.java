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
	 * Sin JOIN a cuentaProveedor/distribuidora: para una factura de COMPRA cuentaProveedor es
	 * null (y para una de CONSIGNACION, distribuidora), asi que un INNER JOIN a cualquiera de
	 * los dos dejaria afuera a la mitad de las filas segun el tipo.
	 */
	@Query("SELECT f FROM Factura f"
			+ " WHERE (:tipo IS NULL OR f.tipo = :tipo)"
			+ "   AND (:cuentaProveedorId IS NULL OR (f.cuentaProveedor IS NOT NULL AND f.cuentaProveedor.id = :cuentaProveedorId))"
			+ "   AND (:distribuidoraId IS NULL OR (f.distribuidora IS NOT NULL AND f.distribuidora.id = :distribuidoraId))"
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

	/** Las facturas pagadas del periodo, para el detalle de Caja: el resumen agrupa, esto lista una por una. */
	@Query("SELECT f FROM Factura f"
			+ " WHERE f.pagada = true AND f.fechaPago >= :desde AND f.fechaPago <= :hasta"
			+ " ORDER BY f.fechaPago DESC")
	List<Factura> buscarPagadasEnRango(@Param("desde") Date desde, @Param("hasta") Date hasta);
}
