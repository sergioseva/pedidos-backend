package com.librosmario.pedidos.repository;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import com.librosmario.pedidos.entity.Recibo;

@RepositoryRestResource(exported = false)
public interface ReciboRepository extends JpaRepository<Recibo, Integer> {

	/**
	 * Consulta explicita en vez de un metodo derivado: los guiones bajos de los nombres de campo
	 * hacen que Spring Data no pueda resolver el path de la propiedad.
	 */
	@Query("SELECT r FROM Recibo r WHERE r.rc_remito_re.re_remito_k = :remitoId")
	Optional<Recibo> findByRemitoId(@Param("remitoId") Integer remitoId);

	/**
	 * Lo efectivamente cobrado (comercios) o pagado (proveedores) en un rango, segun el tipo del
	 * remito al que pertenece el recibo. `rc_monto` ya es el neto congelado al emitir el recibo
	 * (tapa menos comision o menos margen), asi que sumarlo alcanza sin tocar los items.
	 *
	 * Por rc_fecha, no por la fecha del remito: esto es para el cierre de caja, que necesita
	 * saber cuando se movio la plata de verdad, no cuando se liquido la cuenta.
	 */
	@Query("SELECT COALESCE(SUM(r.rc_monto), 0) FROM Recibo r JOIN r.rc_remito_re rem"
			+ " WHERE rem.re_tipo = :tipo AND r.rc_fecha >= :desde AND r.rc_fecha <= :hasta")
	Double totalCobradoPorTipo(@Param("tipo") String tipo, @Param("desde") Date desde, @Param("hasta") Date hasta);

	/**
	 * Lo cobrado a comercios por un medio de pago puntual, para el resumen de Caja: la misma
	 * plata que totalCobradoPorTipo, desglosada por rc_medio_pago en vez de sumada en un solo numero.
	 */
	@Query("SELECT COALESCE(SUM(r.rc_monto), 0) FROM Recibo r JOIN r.rc_remito_re rem"
			+ " WHERE rem.re_tipo = :tipo AND r.rc_medio_pago = :medioPago"
			+ "   AND r.rc_fecha >= :desde AND r.rc_fecha <= :hasta")
	Double totalCobradoPorTipoYMedio(@Param("tipo") String tipo, @Param("medioPago") String medioPago,
			@Param("desde") Date desde, @Param("hasta") Date hasta);

	/**
	 * Los recibos del periodo, para el detalle de Caja: el resumen agrupa, esto lista uno por
	 * uno. JOIN FETCH trae el comercio para poder armar la descripcion sin otra consulta.
	 */
	@Query("SELECT r FROM Recibo r JOIN FETCH r.rc_remito_re rem JOIN FETCH rem.re_comercio_cm"
			+ " WHERE rem.re_tipo = :tipo AND r.rc_fecha >= :desde AND r.rc_fecha <= :hasta"
			+ " ORDER BY r.rc_fecha DESC")
	List<Recibo> buscarPorTipo(@Param("tipo") String tipo, @Param("desde") Date desde, @Param("hasta") Date hasta);
}
