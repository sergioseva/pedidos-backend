package com.librosmario.pedidos.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.security.JwtTokenProvider;

/**
 * Las ventas en consignacion en Consulta de Ventas. El remito 10 de la semilla es justo el caso
 * real: un comercio vendio 'El Principito', pero en la entrega no se habia cargado el proveedor,
 * asi que la venta quedo sin el y fuera de Pendientes de Facturar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class VentaConsignacionTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthenticationManager authenticationManager;

	@Autowired
	private JwtTokenProvider tokenProvider;

	@Autowired
	private JdbcTemplate jdbc;

	private String token;
	private String vendedorToken;

	@BeforeEach
	void setUp() {
		token = tokenFor("test");
		vendedorToken = tokenFor("vendedor");
	}

	private String tokenFor(String username) {
		Authentication auth = authenticationManager.authenticate(
				new UsernamePasswordAuthenticationToken(username, "12345678"));
		return tokenProvider.generateToken(auth);
	}

	@Test
	void elAdminVeLasVentasEnConsignacionDelPeriodo() throws Exception {
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.remitoId == 10)].comercio").value("Zz Comercio Cierre Test"))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].pagado").value(true))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].total").value(3000.0))
				// Lo que de verdad entra: el comercio se queda con el 20%.
				.andExpect(jsonPath("$[?(@.remitoId == 10)].comision").value(20.0))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].neto").value(2400.0))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].items[0].libro").value("El Principito"))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].items[0].facturado").value(false));
		// Las entregas no son ventas.
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-01-01").param("fechaHasta", "2025-12-31"))
				.andExpect(jsonPath("$[*].remitoId", not(hasItem(3))));
	}

	@Test
	void buscaPorComercioYPorLibro() throws Exception {
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + token)
				.param("parametro", "zz comercio").param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(jsonPath("$[*].remitoId", hasItem(10)));
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + token)
				.param("parametro", "principito").param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(jsonPath("$[*].remitoId", hasItem(10)));
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + token)
				.param("parametro", "no existe este libro").param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void cargarElProveedorLaPoneEnPendientesDeFacturar() throws Exception {
		mockMvc.perform(get("/facturas/pendientes").header("Authorization", "Bearer " + token)
				.param("cuentaProveedorId", "3"))
				.andExpect(jsonPath("$[?(@.origen == 'CONSIGNACION')].itemId", not(hasItem(13))));

		mockMvc.perform(put("/remitoitems/13/proveedor").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content("{\"cuentaProveedorId\":3}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/pendientes").header("Authorization", "Bearer " + token)
				.param("cuentaProveedorId", "3"))
				.andExpect(jsonPath("$[?(@.origen == 'CONSIGNACION')].itemId", hasItem(13)));
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].items[0].cuentaProveedor.id").value(3))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].items[0].margenPct").value(40.0));

		// Y el margen se puede corregir a mano, y volver a stock propio.
		mockMvc.perform(put("/remitoitems/13/proveedor").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content("{\"cuentaProveedorId\":3,\"margenPct\":35.0}"))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(jsonPath("$[?(@.remitoId == 10)].items[0].margenPct").value(35.0));
	}

	@Test
	void unItemFacturadoQuedaFijo() throws Exception {
		jdbc.update("UPDATE ri_remito_item SET ri_factura_fa = 1 WHERE ri_remito_item_k = 13");
		mockMvc.perform(put("/remitoitems/13/proveedor").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content("{\"cuentaProveedorId\":3}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void soloSeCorrigenItemsDeUnaVentaEnConsignacion() throws Exception {
		// El item 3 es de una entrega (CONSIGNACION): eso se corrige por titulo en Consignaciones Actuales.
		mockMvc.perform(put("/remitoitems/3/proveedor").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content("{\"cuentaProveedorId\":3}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unVendedorNoPuedeCambiarElProveedor() throws Exception {
		mockMvc.perform(put("/remitoitems/13/proveedor").header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON).content("{\"cuentaProveedorId\":3}"))
				.andExpect(status().isForbidden());
	}

	@Test
	void unVendedorVeLasDeHoyYAyerSinLoContable() throws Exception {
		jdbc.update("UPDATE ri_remito_item SET ri_cuenta_proveedor_cp = 3, ri_margen = 40 WHERE ri_remito_item_k = 13");
		jdbc.update("UPDATE re_remito SET re_fecha = CURRENT_TIMESTAMP WHERE re_remito_k = 10");
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + vendedorToken)
				.param("fechaDesde", "2025-01-01").param("fechaHasta", "2030-12-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.remitoId == 10)].items[0].libro").value("El Principito"))
				.andExpect(jsonPath("$[0].items[0].cuentaProveedor").doesNotExist())
				.andExpect(jsonPath("$[0].items[0].margenPct").doesNotExist());
		jdbc.update("UPDATE re_remito SET re_fecha = DATEADD('DAY', -5, CURRENT_TIMESTAMP) WHERE re_remito_k = 10");
		mockMvc.perform(get("/ventas/consignacion").header("Authorization", "Bearer " + vendedorToken))
				.andExpect(jsonPath("$[*].remitoId", not(hasItem(10))));
	}
}
