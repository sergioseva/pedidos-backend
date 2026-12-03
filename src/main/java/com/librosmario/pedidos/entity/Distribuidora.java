package com.librosmario.pedidos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name="ed_editorial")
public class Distribuidora {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name="ed_editorial_k")
  private int id;
  
  @Column(name="ed_descripcion")
  private String descripcion;

  @Column(name="ed_nro_cuenta")
  private String nroCuenta;

  /**
   * Una distribuidora de la que se compra en firme (queda en stock propio) no tiene sentido como
   * destinatario de una cuenta de proveedor (CuentaProveedor): esa es para la que vende primero y
   * factura despues, con un margen que no aplica aca. Marcarla asi la saca de ese desplegable
   * (ver CuentaProveedorComponent), sin afectar las demas pantallas que listan distribuidoras.
   */
  @Column(name="ed_compra_en_firme", nullable = false)
  private boolean compraEnFirme;

public Distribuidora() {

}
  

public int getId() {
	return id;
}


public void setId(int id) {
	this.id = id;
}


public String getDescripcion() {
	return descripcion;
}
public void setDescripcion(String ed_descripcion) {
	this.descripcion = ed_descripcion;
}

public String getNroCuenta() {
	return nroCuenta;
}

public void setNroCuenta(String nroCuenta) {
	this.nroCuenta = nroCuenta;
}

public boolean isCompraEnFirme() {
	return compraEnFirme;
}

public void setCompraEnFirme(boolean compraEnFirme) {
	this.compraEnFirme = compraEnFirme;
}
}
