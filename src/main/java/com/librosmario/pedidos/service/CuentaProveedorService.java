package com.librosmario.pedidos.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.librosmario.pedidos.entity.CuentaProveedor;
import com.librosmario.pedidos.entity.Distribuidora;
import com.librosmario.pedidos.exception.BadRequestException;
import com.librosmario.pedidos.exception.ResourceNotFoundException;
import com.librosmario.pedidos.payload.ResumenCuentaProveedorDTO;
import com.librosmario.pedidos.repository.CuentaProveedorRepository;
import com.librosmario.pedidos.repository.DistribuidoraRepository;

@Service
public class CuentaProveedorService {

	@Autowired
	CuentaProveedorRepository repository;

	@Autowired
	DistribuidoraRepository distribuidoraRepository;

	public List<CuentaProveedor> findAll() {
		return repository.findAllOrdenadas();
	}

	/** Para el desplegable: cada cuenta de proveedor con cuanto tiene pendiente de facturar. */
	public List<ResumenCuentaProveedorDTO> resumenPendienteDeFacturar() {
		return repository.resumenPendienteDeFacturar();
	}

	public CuentaProveedor findById(Integer id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("CuentaProveedor", "id", id));
	}

	public CuentaProveedor create(CuentaProveedor cuentaProveedor) {
		cuentaProveedor.setDistribuidora(distribuidoraManaged(cuentaProveedor.getDistribuidora()));
		return repository.save(cuentaProveedor);
	}

	public CuentaProveedor update(Integer id, CuentaProveedor detalles) {
		CuentaProveedor cuentaProveedor = findById(id);

		cuentaProveedor.setDistribuidora(distribuidoraManaged(detalles.getDistribuidora()));
		cuentaProveedor.setTitular(detalles.getTitular());
		cuentaProveedor.setMargen(detalles.getMargen());
		cuentaProveedor.setActiva(detalles.isActiva());

		return repository.save(cuentaProveedor);
	}

	public void delete(Integer id) {
		CuentaProveedor cuentaProveedor = findById(id);
		repository.delete(cuentaProveedor);
	}

	private Distribuidora distribuidoraManaged(Distribuidora distribuidora) {
		if (distribuidora == null || distribuidora.getId() <= 0) {
			throw new BadRequestException("Falta la distribuidora de la cuenta de proveedor");
		}
		return distribuidoraRepository.findById(distribuidora.getId())
				.orElseThrow(() -> new ResourceNotFoundException("Distribuidora", "id", distribuidora.getId()));
	}
}
