package com.librosmario.pedidos.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.librosmario.pedidos.security.JwtTokenProvider;

/**
 * Cuenta 1 (distribuidora 1, sin titular, margen 40%). Cuenta 2 (distribuidora 2, SERGIO,
 * margen 45%).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class VentaItemControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthenticationManager authenticationManager;

	@Autowired
	private JwtTokenProvider tokenProvider;

	private String token;

	@BeforeEach
	void setUp() {
		Authentication auth = authenticationManager.authenticate(
				new UsernamePasswordAuthenticationToken("test", "12345678"));
		token = tokenProvider.generateToken(auth);
	}

	private int venderDeCuentaProveedor(Integer cuentaProveedorId) throws Exception {
		String cuenta = cuentaProveedorId == null ? "" : ",\"cuentaProveedor\":{\"id\":" + cuentaProveedorId + "}";
		String response = mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"items\":[{\"isbn\":\"999\",\"libro\":\"Libro de proveedor\",\"cantidad\":1,"
						+ "\"precio\":1000.0" + cuenta + "}]}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.items[0].id")).intValue();
	}

	@Test
	void cambiaLaCuentaDeProveedorDeUnItemYaVendido() throws Exception {
		int itemId = venderDeCuentaProveedor(1);

		mockMvc.perform(put("/ventaitems/" + itemId + "/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":2}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "2"))
				.andExpect(jsonPath("$[?(@.libro == 'Libro de proveedor')].margenPct").value(45.0));
	}

	@Test
	void puedeVolverAStockPropio() throws Exception {
		int itemId = venderDeCuentaProveedor(1);

		mockMvc.perform(put("/ventaitems/" + itemId + "/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":null}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void unItemYaFacturadoNoSePuedeCambiar() throws Exception {
		int itemId = venderDeCuentaProveedor(1);
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"CONSIGNACION\",\"cuentaProveedorId\":1,\"numero\":\"F-ITEM-1\",\"monto\":600.0}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(put("/ventaitems/" + itemId + "/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":2}"))
				.andExpect(status().isBadRequest());
	}

	/** Una factura se puede asignar en tandas: la pantalla necesita cuanto tiene ya para decir cuanto falta. */
	@Test
	void laFacturaDiceCuantoTieneYaAsignado() throws Exception {
		int itemA = venderDeCuentaProveedor(1);
		int itemB = venderDeCuentaProveedor(1);
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"CONSIGNACION\",\"cuentaProveedorId\":1,\"numero\":\"F-ASIG-1\",\"monto\":1100.0}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		String montoAsignado = "$[?(@.id == " + facturaId + ")].montoAsignado";

		mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath(montoAsignado).value(0.0));

		// El segundo con el margen corregido al asignar: 1000 - 40% + 1000 - 50%.
		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemA + "},"
						+ "{\"origen\":\"VENTA\",\"itemId\":" + itemB + ",\"margenPct\":50.0}]}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath(montoAsignado).value(1100.0));
	}

	@Test
	void puedePisarElMargenDeLaCuentaNuevaAlCambiarDeProveedor() throws Exception {
		int itemId = venderDeCuentaProveedor(1);

		mockMvc.perform(put("/ventaitems/" + itemId + "/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":2,\"margenPct\":30.0}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "2"))
				.andExpect(jsonPath("$[?(@.libro == 'Libro de proveedor')].margenPct").value(30.0));
	}

	@Test
	void puedeCorregirElMargenSinCambiarDeCuenta() throws Exception {
		int itemId = venderDeCuentaProveedor(1);

		mockMvc.perform(put("/ventaitems/" + itemId + "/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":1,\"margenPct\":12.5}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(jsonPath("$[?(@.libro == 'Libro de proveedor')].margenPct").value(12.5));
	}

	@Test
	void unMargenFueraDeRangoEsRechazado() throws Exception {
		int itemId = venderDeCuentaProveedor(1);

		mockMvc.perform(put("/ventaitems/" + itemId + "/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":1,\"margenPct\":150.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void cambiarAUnaCuentaInexistenteEsRechazada() throws Exception {
		int itemId = venderDeCuentaProveedor(1);

		mockMvc.perform(put("/ventaitems/" + itemId + "/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":999}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void unItemInexistenteEsRechazado() throws Exception {
		mockMvc.perform(put("/ventaitems/999999/proveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":1}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(put("/ventaitems/1/proveedor")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":1}"))
				.andExpect(status().isUnauthorized());
	}
}
