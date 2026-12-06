package com.librosmario.pedidos.payload;

import java.util.List;

/**
 * Pedido de "asignar factura": marca items ya vendidos (de mostrador o vendidos en consignacion
 * por un comercio) como cubiertos por una factura que llego. Permite corregir el margen de cada
 * item en el mismo paso, porque es justamente cuando llega la factura real que se sabe el
 * porcentaje exacto.
 */
public class AsignarFacturaDTO {

	private List<ItemAsignado> items;

	public List<ItemAsignado> getItems() {
		return items;
	}

	public void setItems(List<ItemAsignado> items) {
		this.items = items;
	}

	public static class ItemAsignado {
		/** PendienteFacturarDTO.ORIGEN_VENTA o ORIGEN_CONSIGNACION: de que tabla es itemId. */
		private String origen;
		private Integer itemId;
		private Double margenPct;

		public String getOrigen() {
			return origen;
		}

		public void setOrigen(String origen) {
			this.origen = origen;
		}

		public Integer getItemId() {
			return itemId;
		}

		public void setItemId(Integer itemId) {
			this.itemId = itemId;
		}

		public Double getMargenPct() {
			return margenPct;
		}

		public void setMargenPct(Double margenPct) {
			this.margenPct = margenPct;
		}
	}
}
