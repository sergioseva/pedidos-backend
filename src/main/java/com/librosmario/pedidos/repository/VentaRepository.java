package com.librosmario.pedidos.repository;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.Venta;
import com.librosmario.pedidos.payload.VentaPorDiaDTO;

/** Not exported: ventas are reached only through VentaController, which enforces who may read them. */
@RepositoryRestResource(exported = false)
public interface VentaRepository extends JpaRepository<Venta, Integer>, JpaSpecificationExecutor<Venta> {

	/**
	 * Revenue per day, summed FROM THE LINES.
	 *
	 * The join multiplies each Venta row once per line it has. That is why tickets are counted with
	 * count(distinct v.id) and why sum(v.total) must NEVER be added to this query -- summing the
	 * ticket total across a fanned-out join would silently multiply a 3-line sale by three and
	 * report confident, wrong money. Range totals live in resumen(), which does not join.
	 */
	@Query("SELECT new com.librosmario.pedidos.payload.VentaPorDiaDTO("
			+ "  year(v.fecha), month(v.fecha), day(v.fecha),"
			+ "  count(distinct v.id),"
			+ "  coalesce(sum(i.cantidad), 0L),"
			+ "  coalesce(sum(i.cantidad * i.precio), 0D))"
			+ " FROM Venta v LEFT JOIN v.items i"
			+ " WHERE v.fecha >= :desde AND v.fecha <= :hasta"
			+ " GROUP BY year(v.fecha), month(v.fecha), day(v.fecha)"
			+ " ORDER BY year(v.fecha) DESC, month(v.fecha) DESC, day(v.fecha) DESC")
	List<VentaPorDiaDTO> ventasPorDia(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/** Descuentos de ticket por dia (anio, mes, dia, suma), para restarlos de ventasPorDia. */
	@Query("SELECT year(v.fecha), month(v.fecha), day(v.fecha), sum(v.descuento) FROM Venta v"
			+ " WHERE v.fecha >= :desde AND v.fecha <= :hasta AND v.descuento > 0"
			+ " GROUP BY year(v.fecha), month(v.fecha), day(v.fecha)")
	List<Object[]> descuentosPorDia(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/** Lo descontado en tickets del rango, para el resultado del mes. No hay join. */
	@Query("SELECT coalesce(sum(v.descuento), 0D) FROM Venta v WHERE v.fecha >= :desde AND v.fecha <= :hasta")
	Double totalDescuentos(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/** Tickets in a range. */
	@Query("SELECT count(v) FROM Venta v WHERE v.fecha >= :desde AND v.fecha <= :hasta")
	long contarVentas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/** Revenue in a range. No join here, so ve_total is safe to sum. */
	@Query("SELECT coalesce(sum(v.total), 0D) FROM Venta v WHERE v.fecha >= :desde AND v.fecha <= :hasta")
	Double totalVendido(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/** Units sold in a range. Kept as its own query because it needs the join the others must avoid. */
	@Query("SELECT coalesce(sum(i.cantidad), 0L) FROM Venta v JOIN v.items i"
			+ " WHERE v.fecha >= :desde AND v.fecha <= :hasta")
	Long unidadesVendidas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/**
	 * Lo vendido de mostrador (stock propio) en el rango, para el resultado del mes y el cierre
	 * de caja: SUMA POR LINEA y no por ve_total, porque un mismo ticket puede mezclar un libro de
	 * mostrador con uno de una cuenta de proveedor, y el de proveedor ya se cuenta aparte por su
	 * margen (VentaItem.getGanancia()) -- sumarlo tambien aca lo contaria dos veces.
	 */
	@Query("SELECT coalesce(sum(i.cantidad * i.precio), 0D) FROM Venta v JOIN v.items i"
			+ " WHERE v.fecha >= :desde AND v.fecha <= :hasta AND i.cuentaProveedor IS NULL")
	Double totalVendidoMostrador(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/**
	 * Lo que entro por un medio de pago puntual con las ventas, para el resumen de Caja: lo cobrado
	 * en las ventas que lo tienen de principal, menos lo que de esas se pago con otros medios, mas
	 * las partes que se pagaron con el en ventas de otro principal. Son tres consultas y no un join:
	 * unir ve_venta con sus pagos repetiria ve_total una vez por cada parte.
	 */
	default double totalPorMedioPago(String medioPago, LocalDateTime desde, LocalDateTime hasta) {
		return cobradoConPrincipal(medioPago, desde, hasta)
				- otrosPagosDelPrincipal(medioPago, desde, hasta)
				+ otrosPagosPorMedio(medioPago, desde, hasta);
	}

	/** El ticket menos la seña (que ya entro el dia del pedido) de las ventas con ese principal. */
	@Query("SELECT coalesce(sum(v.total - coalesce(v.senia, 0D)), 0D) FROM Venta v"
			+ " WHERE v.medioPago = :medioPago AND v.fecha >= :desde AND v.fecha <= :hasta")
	double cobradoConPrincipal(@Param("medioPago") String medioPago, @Param("desde") LocalDateTime desde,
			@Param("hasta") LocalDateTime hasta);

	/** Lo que las ventas con ese principal cobraron por otros medios. */
	@Query("SELECT coalesce(sum(p.monto), 0D) FROM VentaPago p JOIN p.venta v"
			+ " WHERE v.medioPago = :medioPago AND v.fecha >= :desde AND v.fecha <= :hasta")
	double otrosPagosDelPrincipal(@Param("medioPago") String medioPago, @Param("desde") LocalDateTime desde,
			@Param("hasta") LocalDateTime hasta);

	/** Las partes pagadas con ese medio en ventas que tienen otro de principal. */
	@Query("SELECT coalesce(sum(p.monto), 0D) FROM VentaPago p JOIN p.venta v"
			+ " WHERE p.medioPago = :medioPago AND v.fecha >= :desde AND v.fecha <= :hasta")
	double otrosPagosPorMedio(@Param("medioPago") String medioPago, @Param("desde") LocalDateTime desde,
			@Param("hasta") LocalDateTime hasta);

	/** Las señas de pedido descontadas por las ventas del rango, para el cierre de caja. */
	@Query("SELECT coalesce(sum(v.senia), 0D) FROM Venta v WHERE v.fecha >= :desde AND v.fecha <= :hasta")
	Double totalSeniaDescontada(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	boolean existsByPedidoId(Integer pedidoId);

	/** Lo cobrado con ventas sin medio de pago (anteriores a que se pidiera): no cae en ninguna cuenta. */
	@Query("SELECT coalesce(sum(v.total - coalesce(v.senia, 0D)), 0D) FROM Venta v"
			+ " WHERE v.medioPago IS NULL AND v.fecha >= :desde AND v.fecha <= :hasta")
	Double totalSinMedio(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

	/** Las ventas del periodo, para el detalle de Caja: el resumen agrupa, esto lista una por una. */
	@Query("SELECT v FROM Venta v WHERE v.fecha >= :desde AND v.fecha <= :hasta ORDER BY v.fecha DESC")
	List<Venta> buscarEnRango(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
