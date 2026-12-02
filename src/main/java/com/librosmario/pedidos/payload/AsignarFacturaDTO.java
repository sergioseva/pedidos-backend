package com.librosmario.pedidos.payload;

import java.util.List;

/**
 * Pedido de "asignar factura": marca items de venta ya vendidos como cubiertos por una factura
 * que llego. Permite corregir el margen de cada item en el mismo paso, porque es justamente
 * cuando llega la factura real que se sabe el porcentaje exacto.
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
		private Integer ventaItemId;
		private Double margenPct;

		public Integer getVentaItemId() {
			return ventaItemId;
		}

		public void setVentaItemId(Integer ventaItemId) {
			this.ventaItemId = ventaItemId;
		}

		public Double getMargenPct() {
			return margenPct;
		}

		public void setMargenPct(Double margenPct) {
			this.margenPct = margenPct;
		}
	}
}
