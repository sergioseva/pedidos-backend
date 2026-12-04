package com.librosmario.pedidos.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * La cuenta 1 es la distribuidora 'Distribuidora test' sin titular, margen 40%. La cuenta 2 es
 * 'Distribuidora test 2' a nombre de Sergio, margen 45%.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class CuentaProveedorControllerTest {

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

	/** Ordenadas por distribuidora: 'Distribuidora test' va antes que 'Distribuidora test 2'. */
	@Test
	void getAllCuentasProveedor() throws Exception {
		mockMvc.perform(get("/cuentasproveedor")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isArray())
				.andExpect(jsonPath("$[0].distribuidora.descripcion").value("Distribuidora test"))
				.andExpect(jsonPath("$[0].margen").value(40.0))
				.andExpect(jsonPath("$[1].titular").value("SERGIO"));
	}

	@Test
	void getCuentaProveedorById() throws Exception {
		mockMvc.perform(get("/cuentasproveedor/2")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.titular").value("SERGIO"))
				.andExpect(jsonPath("$.margen").value(45.0));
	}

	@Test
	void getCuentaProveedorNotFound() throws Exception {
		mockMvc.perform(get("/cuentasproveedor/999")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	@Test
	void createCuentaProveedor() throws Exception {
		mockMvc.perform(post("/cuentasproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":1},\"titular\":\"NATALIA\",\"margen\":35.0}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.titular").value("NATALIA"))
				.andExpect(jsonPath("$.margen").value(35.0))
				.andExpect(jsonPath("$.distribuidora.id").value(1))
				.andExpect(jsonPath("$.id").isNumber());
	}

	/** Sin distribuidora no hay a quien consignarle: el servicio lo rechaza con un 400, no un 500. */
	@Test
	void createCuentaProveedorSinDistribuidoraEsRechazada() throws Exception {
		mockMvc.perform(post("/cuentasproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"titular\":\"SERGIO\",\"margen\":10.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void createCuentaProveedorConDistribuidoraInexistenteEsRechazada() throws Exception {
		mockMvc.perform(post("/cuentasproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":999},\"margen\":10.0}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void updateCuentaProveedor() throws Exception {
		mockMvc.perform(put("/cuentasproveedor/1")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":1},\"margen\":50.0}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.margen").value(50.0));

		mockMvc.perform(get("/cuentasproveedor/1").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.margen").value(50.0));
	}

	@Test
	void deleteCuentaProveedor() throws Exception {
		// La 1 ya tiene una cuenta sin titular (ver javadoc de la clase): con titular es otra cuenta.
		String response = mockMvc.perform(post("/cuentasproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":1},\"titular\":\"NATALIA\"}"))
				.andReturn().getResponse().getContentAsString();

		String id = response.replaceAll(".*\"id\":(\\d+).*", "$1");

		mockMvc.perform(delete("/cuentasproveedor/" + id)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());
	}

	/** El reclamo real: una distribuidora termino con dos cuentas iguales en produccion. */
	@Test
	void createCuentaProveedorDuplicadaEsRechazada() throws Exception {
		// La cuenta 1 ya es distribuidora 1 sin titular (cuenta compartida).
		mockMvc.perform(post("/cuentasproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":1},\"margen\":99.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void createCuentaProveedorDuplicadaPorTitularEsRechazada() throws Exception {
		// La cuenta 2 ya es distribuidora 2 a nombre de SERGIO.
		mockMvc.perform(post("/cuentasproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":2},\"titular\":\"SERGIO\",\"margen\":10.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void createCuentaProveedorDeOtroTitularEnLaMismaDistribuidoraNoEsRechazada() throws Exception {
		// Misma distribuidora que la cuenta 2, pero NATALIA en vez de SERGIO: cuenta distinta.
		mockMvc.perform(post("/cuentasproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":2},\"titular\":\"NATALIA\",\"margen\":20.0}"))
				.andExpect(status().isCreated());
	}

	@Test
	void updateCuentaProveedorAIgualarOtraExistenteEsRechazada() throws Exception {
		// Mover la cuenta 1 (distribuidora 1, sin titular) a la combinacion de la cuenta 2
		// (distribuidora 2, SERGIO) la dejaria duplicada con esa.
		mockMvc.perform(put("/cuentasproveedor/1")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"distribuidora\":{\"id\":2},\"titular\":\"SERGIO\",\"margen\":40.0}"))
				.andExpect(status().isBadRequest());
	}

	/**
	 * El desplegable muestra cuanto tiene pendiente de facturar cada cuenta, bruto y neto. La
	 * cuenta 2 (Sergio) tiene una venta de 2 x 1000 sin factura asignada: 2000 de total, margen
	 * 45% -> 1100 a facturar.
	 */
	@Test
	void elResumenTraeLoQueTieneCadaCuentaPendienteDeFacturar() throws Exception {
		mockMvc.perform(get("/cuentasproveedor/pendiente")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.titular == 'SERGIO')].totalPendiente").value(2000.0))
				.andExpect(jsonPath("$[?(@.titular == 'SERGIO')].montoPendiente").value(1100.0))
				.andExpect(jsonPath("$[?(@.titular == 'SERGIO')].distribuidora").value("Distribuidora test 2"));
	}

	@Test
	void elResumenRequiereAutenticacion() throws Exception {
		mockMvc.perform(get("/cuentasproveedor/pendiente"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/cuentasproveedor"))
				.andExpect(status().isUnauthorized());
	}
}
