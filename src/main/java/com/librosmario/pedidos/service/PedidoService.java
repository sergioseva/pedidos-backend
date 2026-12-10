package com.librosmario.pedidos.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.MedioPago;
import com.librosmario.pedidos.entity.Pedido;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.PedidoSeniaDTO;
import com.librosmario.pedidos.entity.PedidoItem;
import com.librosmario.pedidos.repository.PedidoItemRepository;
import com.librosmario.pedidos.repository.PedidoRepository;
import com.librosmario.pedidos.repository.specifications.PedidoSpecifications;

@Service
public class PedidoService {

	private static final Logger logger = LogManager.getLogger(PedidoService.class);

	@Autowired
	PedidoRepository repository;
	
	@Autowired 
	PedidoItemRepository pedidoItemRepository;
	
	Specification<Pedido> specification;
	
	public Pedido createPedido(Pedido pedido){
		validarSenia(pedido);
		// La fecha del pedido es tambien la de la seña en Caja: la pone el servidor, no el reloj (ni
		// la zona horaria) del navegador.
		pedido.setFecha(LocalDateTime.now());
        for (PedidoItem pi : pedido.getPedidoItems()) {
            pi.setPedido(pedido);
        }

        repository.save(pedido);
		logger.info("Pedido created for client '{}' with {} items", pedido.getCliente().getNombre(), pedido.getPedidoItems().size());

		return pedido;
		
	}
	
	/**
	 * Una seña es plata que entra a Caja, asi que tiene que decir por donde entro. Sin seña el medio
	 * se descarta: un pedido sin seña no movio plata.
	 */
	private void validarSenia(Pedido pedido) {
		double senia = pedido.getSenia() == null ? 0d : pedido.getSenia();
		if (senia < 0) {
			throw new BadRequestException("La seña no puede ser negativa");
		}
		if (senia == 0) {
			pedido.setMedioPago(null);
			return;
		}
		if (pedido.getTotal() != null && senia > pedido.getTotal()) {
			throw new BadRequestException("La seña no puede superar el total del pedido");
		}
		if (pedido.getMedioPago() == null || !MedioPago.VALORES.contains(pedido.getMedioPago())) {
			throw new BadRequestException("Falta el medio de pago de la seña");
		}
	}

	/**
	 * Cuanto para atras se ofrecen pedidos señados al vender. Hasta V28 una venta nunca se vinculaba
	 * a su pedido, asi que todo pedido viejo con seña figura "sin retirar" aunque se haya retirado
	 * hace años: sin un limite la lista eran mas de mil, casi todos ya entregados.
	 */
	static final int DIAS_SENIA_PENDIENTE = 90;

	/** Pedidos con seña de los ultimos DIAS_SENIA_PENDIENTE dias que no se retiraron, para la venta. */
	public List<PedidoSeniaDTO> seniasSinRetirar(Integer clienteId) {
		LocalDateTime desde = LocalDateTime.now().minusDays(DIAS_SENIA_PENDIENTE);
		return repository.buscarConSeniaSinRetirar(clienteId, desde).stream().map(PedidoSeniaDTO::new).toList();
	}

	public List<Pedido> findByAll(String libro,String cliente, String fechaDesde, String fechaHasta ) {

		specification = Specification
				.where(libro == null ? null : PedidoSpecifications.getPedidosConLibro(libro))
				.and(cliente == null ? null : PedidoSpecifications.clienteContains(cliente));
		addDates(fechaDesde,fechaHasta);
		return repository.findAll(specification); 
	}
	
	public List<Pedido> findByAny(String expression, String fechaDesde, String fechaHasta ) {
		specification = Specification
				.where(PedidoSpecifications.getPedidosConLibro(expression).or(PedidoSpecifications.clienteContains(expression)))
				;
		addDates(fechaDesde,fechaHasta);
		return repository.findAll(specification); 
	}
	
	private void addDates(String fechaDesde, String fechaHasta){
    	
    	DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    	specification=specification.and(fechaDesde == null ? null : PedidoSpecifications.pedidoFechaGreaterOrEquals(LocalDateTime.parse(fechaDesde + " 00:00:00", formatter)));
    	specification=specification.and(fechaHasta == null ? null : PedidoSpecifications.pedidoFechaLessOrEquals(LocalDateTime.parse(fechaHasta + " 00:00:00", formatter)));
		;
		
	}

}
