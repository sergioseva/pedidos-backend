package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.RemitoItem;
import com.librosmario.pedidos.payload.ConsignacionEstadoCuentaDTO;

@RepositoryRestResource(exported = false)
public interface RemitoItemRepository extends JpaRepository<RemitoItem, Integer> {

	/**
	 * Saldo en la calle por comercio y titulo: entregado - devuelto - vendido.
	 *
	 * Los tres movimientos son remitos y viven en la misma tabla, asi que una sola pasada con
	 * sumas condicionales alcanza. El HAVING descarta los titulos ya saldados, que son la mayoria
	 * con el tiempo y no aportan nada a una pantalla cuyo objeto es decidir que liquidar.
	 *
	 * Agrupa por nombre y no por ISBN porque los items cargados a mano suelen venir sin ISBN, y
	 * agrupar por una clave nula juntaria titulos distintos en una sola fila. El precio se toma
	 * con max() sobre el vigente -- el actualizado si lo hay, si no el de la entrega -- porque
	 * dentro del grupo es el mismo salvo que haya cambiado entre entregas.
	 *
	 * El filtro por libro va en la consulta y no en la pantalla: la gracia de tener que elegir un
	 * negocio o un titulo es no traer todo, asi que filtrar despues de traerlo no serviria.
	 *
	 * El filtro de fechas se aplica solo a las entregas. Acotarlo tambien a las bajas dejaria
	 * afuera retiros y ventas posteriores al rango y el saldo saldria inflado.
	 *
	 * El orden va por TRIM del titulo: buena parte del catalogo tiene el nombre con espacios
	 * adelante, y sin recortarlos esos titulos se van todos al principio de la lista y el listado
	 * se ve desordenado.
	 */
	@Query("SELECT new com.librosmario.pedidos.payload.ConsignacionEstadoCuentaDTO("
			+ "  c.id, c.descripcion, i.ri_isbn, i.ri_nombre_libro, i.ri_autor, i.ri_editorial,"
			+ "  coalesce(sum(CASE WHEN r.re_tipo = 'CONSIGNACION' THEN i.ri_cantidad ELSE 0 END), 0L),"
			+ "  coalesce(sum(CASE WHEN r.re_tipo = 'RETIRO' THEN i.ri_cantidad ELSE 0 END), 0L),"
			+ "  coalesce(sum(CASE WHEN r.re_tipo = 'VENTA_CONSIGNACION' THEN i.ri_cantidad ELSE 0 END), 0L),"
			+ "  coalesce(max(coalesce(i.ri_precio_actual, i.ri_precio)), 0D))"
			+ " FROM RemitoItem i JOIN i.ri_remito_re r JOIN r.re_comercio_cm c"
			+ " WHERE r.re_tipo IN ('CONSIGNACION', 'RETIRO', 'VENTA_CONSIGNACION')"
			+ "   AND (:comercioId IS NULL OR c.id = :comercioId)"
			+ "   AND (:libro IS NULL OR lower(i.ri_nombre_libro) LIKE lower(concat('%', :libro, '%')))"
			+ "   AND (r.re_tipo <> 'CONSIGNACION'"
			+ "        OR ((:desde IS NULL OR r.re_fecha >= :desde)"
			+ "            AND (:hasta IS NULL OR r.re_fecha <= :hasta)))"
			+ " GROUP BY c.id, c.descripcion, i.ri_isbn, i.ri_nombre_libro, i.ri_autor, i.ri_editorial"
			+ " HAVING sum(CASE WHEN r.re_tipo = 'CONSIGNACION' THEN i.ri_cantidad ELSE -i.ri_cantidad END) > 0"
			+ " ORDER BY c.descripcion ASC, TRIM(i.ri_nombre_libro) ASC")
	List<ConsignacionEstadoCuentaDTO> estadoCuentaConsignacion(@Param("comercioId") Integer comercioId,
			@Param("libro") String libro, @Param("desde") Date desde, @Param("hasta") Date hasta);

	/**
	 * Items de consignacion de un comercio, para poder actualizarles el precio. Solo los de
	 * entrega: los de retiro y venta son movimientos ya cerrados y no se retocan.
	 *
	 * Ordenado por fecha de entrega: LiquidacionConsignacionService tambien usa esta lista para
	 * saber de que cuenta de proveedor viene cada titulo al liquidar una venta, y si un mismo
	 * titulo se entrego mas de una vez con cuentas distintas, se queda con la de la entrega mas
	 * reciente (la ultima que pisa el mapa, ver cuentaProveedorPorTitulo).
	 */
	@Query("SELECT i FROM RemitoItem i JOIN i.ri_remito_re r"
			+ " WHERE r.re_tipo = 'CONSIGNACION' AND r.re_comercio_cm.id = :comercioId"
			+ " ORDER BY r.re_fecha ASC")
	List<RemitoItem> itemsDeConsignacion(@Param("comercioId") Integer comercioId);

	/**
	 * Lo que los comercios vendieron en consignacion en el periodo, para mostrarlo en Consulta de
	 * Ventas junto a las de mostrador. `texto` (ya en minusculas y con %) busca en titulo, ISBN y
	 * comercio; null trae todo.
	 */
	@Query("SELECT i FROM RemitoItem i JOIN FETCH i.ri_remito_re r LEFT JOIN FETCH r.re_comercio_cm c"
			+ " LEFT JOIN FETCH i.cuentaProveedor"
			+ " WHERE r.re_tipo = 'VENTA_CONSIGNACION' AND r.re_fecha >= :desde AND r.re_fecha <= :hasta"
			+ " AND (:texto IS NULL OR lower(i.ri_nombre_libro) LIKE :texto OR lower(i.ri_isbn) LIKE :texto"
			+ "      OR lower(c.descripcion) LIKE :texto)"
			+ " ORDER BY r.re_fecha DESC, r.re_remito_k DESC, i.ri_remito_item_k ASC")
	List<RemitoItem> ventasDeConsignacion(@Param("desde") java.util.Date desde, @Param("hasta") java.util.Date hasta,
			@Param("texto") String texto);

	/**
	 * Lo que un comercio vendio en consignacion de una cuenta de proveedor, todavia sin facturar.
	 * Solo los remitos de VENTA_CONSIGNACION: una entrega (CONSIGNACION) todavia no es una venta,
	 * y un retiro no vendio nada.
	 */
	@Query("SELECT i FROM RemitoItem i JOIN i.ri_remito_re r"
			+ " WHERE r.re_tipo = 'VENTA_CONSIGNACION' AND i.cuentaProveedor IS NOT NULL AND i.factura IS NULL"
			+ "   AND (:cuentaProveedorId IS NULL OR i.cuentaProveedor.id = :cuentaProveedorId)"
			+ " ORDER BY r.re_fecha ASC")
	List<RemitoItem> pendientesDeFacturar(@Param("cuentaProveedorId") Integer cuentaProveedorId);

	/**
	 * Para validar al asignar: todos los items tienen que existir, estar sin factura y ser de esa
	 * cuenta. Via @Query y no "findByIdIn"/derivado por nombre: la clave primaria de RemitoItem se
	 * llama ri_remito_item_k (no id), y el parser de nombres de Spring Data no la reconoce bien
	 * por el guion bajo del medio.
	 */
	@Query("SELECT i FROM RemitoItem i WHERE i.ri_remito_item_k IN :ids")
	List<RemitoItem> buscarPorId(@Param("ids") List<Integer> ids);

	/** Igual que VentaItemRepository.sinFacturarHasta, para lo que vendieron los comercios. */
	@Query("SELECT i FROM RemitoItem i JOIN i.ri_remito_re r LEFT JOIN i.factura f"
			+ " WHERE r.re_tipo = 'VENTA_CONSIGNACION' AND i.cuentaProveedor IS NOT NULL AND r.re_fecha <= :hasta"
			+ "   AND (f IS NULL OR f.fecha > :hasta)")
	List<RemitoItem> sinFacturarHasta(@Param("hasta") Date hasta);

	/** Lo ya asignado a cada factura ([facturaId, monto]), con la misma cuenta que RemitoItem.getMontoAFacturar. */
	@Query("SELECT i.factura.id, sum(coalesce(i.ri_cantidad, 0) * coalesce(i.ri_precio_actual, i.ri_precio, 0D)"
			+ " * (100D - coalesce(i.margenPct, 0D)) / 100D)"
			+ " FROM RemitoItem i WHERE i.factura.id IN :facturaIds GROUP BY i.factura.id")
	List<Object[]> montoAsignadoPorFactura(@Param("facturaIds") List<Integer> facturaIds);

	/** Para no poder borrar una factura que ya tiene ventas en consignacion asignadas. */
	boolean existsByFacturaId(Integer facturaId);
}
