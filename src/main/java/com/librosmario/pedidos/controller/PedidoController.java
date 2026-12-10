package com.librosmario.pedidos.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.repository.query.Param;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.librosmario.pedidos.entity.Pedido;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.payload.PedidoSeniaDTO;
import com.librosmario.pedidos.service.PedidoService;

@RestController
public class PedidoController {
	
	@Autowired 
	PedidoService service;
	
	

    @PostMapping(value="/pedidos",consumes={"application/json"})
    public ResponseEntity<Pedido> createPedido(@RequestBody Pedido pedido){
    	
    	try {
    		service.createPedido(pedido);
    		return new ResponseEntity<Pedido>(pedido,HttpStatus.CREATED);
    	} catch (BadRequestException e) {
    		// Un dato invalido (seña sin medio de pago, por ejemplo) es un 400 con su mensaje, no un 500.
    		throw e;
    	} catch (Exception e) {
    		throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "There was an error saving the pedido", e);
    		//return new ResponseEntity<Pedido>(e.getMessage(),HttpStatus.INTERNAL_SERVER_ERROR);
    	}
    }
    
    /** Para la pantalla de venta: los pedidos con seña de un cliente (o de todos) que no se retiraron. */
    @GetMapping(value = "/pedidos/seniasSinRetirar")
    public ResponseEntity<List<PedidoSeniaDTO>> seniasSinRetirar(@RequestParam(required = false) Integer clienteId) {
    	return ResponseEntity.ok(service.seniasSinRetirar(clienteId));
    }

    @GetMapping( value = "/pedidos/search/findByAny")
    public ResponseEntity<List<Pedido>> findByAny(@Param("parametro") String parametro,
    											  @Param("fechaDesde") String fechaDesde,
    											  @Param("fechaHasta") String fechaHasta) {
    	
    	List<Pedido> pedidos=service.findByAny(parametro,fechaDesde,fechaHasta);
    	return ResponseEntity.ok(pedidos); 
    	
    }
    
    @GetMapping( value = "/pedidos/search/findByAll")
    public ResponseEntity<List<Pedido>> findByAll(@Param("libro") String libro,
    											  @Param("cliente") String cliente,
    											  @Param("fechaDesde") String fechaDesde,
    											  @Param("fechaHasta") String fechaHasta
    		) {

    	
    	List<Pedido> pedidos=service.findByAll(libro,cliente,fechaDesde,fechaHasta);
    	return ResponseEntity.ok(pedidos); 
    	
    }
    


}
