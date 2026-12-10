package com.librosmario.pedidos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.librosmario.pedidos.security.JwtTokenProvider;

/**
 * Arrancar el control de caja a mitad de mes: el sistema se empezo a usar el 8 de diciembre de
 * 2026, asi que ni un cierre de noviembre (faltan del 1 al 7) ni esperar al de diciembre servian.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public class SaldoInicialCajaTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthenticationManager authenticationManager;

	@Autowired
	private JwtTokenProvider tokenProvider;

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
	void elCierreDelMesComparaDesdeElSaldoInicial() throws Exception {
		cargar("2025-12-08", 1000.0, 2000.0, 300.0).andExpect(status().isOk());

		String dic = json(get("/cierrecaja").param("mes", "2025-12"));
		assertEquals("2025-12-08", JsonPath.read(dic, "$.saldoInicialFecha"));
		assertEquals("2025-12-08", JsonPath.read(dic, "$.desde"));
		assertEquals(1000.0, numero(dic, "$.cuentas[0].saldoInicial"), 0.001);
		assertEquals(2000.0, numero(dic, "$.cuentas[1].saldoInicial"), 0.001);

		// Los movimientos cuentan desde el 8, no desde el 1: lo de antes no tiene con que compararse.
		String desdeEl8 = json(get("/caja/saldos").param("fechaDesde", "2025-12-08").param("fechaHasta", "2025-12-31"));
		for (int i = 0; i < 3; i++) {
			assertEquals(numero(desdeEl8, "$.cuentas[" + i + "].movimientos"), numero(dic, "$.cuentas[" + i + "].movimientos"), 0.001);
			assertEquals(numero(dic, "$.cuentas[" + i + "].saldoInicial") + numero(dic, "$.cuentas[" + i + "].movimientos"),
					numero(dic, "$.cuentas[" + i + "].saldoFinal"), 0.001);
		}
		assertEquals(numero(dic, "$.cuentas[0].saldoFinal") + numero(dic, "$.cuentas[1].saldoFinal")
				+ numero(dic, "$.cuentas[2].saldoFinal"), numero(dic, "$.saldoTeorico"), 0.001);
	}

	@Test
	void losPeriodosSeEncadenanDesdeElSaldoInicial() throws Exception {
		cargar("2025-12-08", 1000.0, 2000.0, 300.0).andExpect(status().isOk());

		String primera = json(get("/caja/saldos").param("fechaDesde", "2025-12-08").param("fechaHasta", "2025-12-14"));
		String segunda = json(get("/caja/saldos").param("fechaDesde", "2025-12-15").param("fechaHasta", "2025-12-31"));
		String todo = json(get("/caja/saldos").param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"));
		assertEquals("2025-12-08", JsonPath.read(todo, "$.desde"));
		for (int i = 0; i < 3; i++) {
			assertEquals(numero(primera, "$.cuentas[" + i + "].saldoFinal"), numero(segunda, "$.cuentas[" + i + "].saldoInicial"), 0.001);
			assertEquals(numero(todo, "$.cuentas[" + i + "].saldoFinal"), numero(segunda, "$.cuentas[" + i + "].saldoFinal"), 0.001);
		}
	}

	@Test
	void antesDelSaldoInicialNoHaySaldo() throws Exception {
		cargar("2025-12-08", 1000.0, 2000.0, 300.0).andExpect(status().isOk());
		mockMvc.perform(get("/caja/saldos").header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-05"))
				.andExpect(jsonPath("$.saldoInicialFecha").doesNotExist())
				.andExpect(jsonPath("$.cuentas[0].saldoFinal").doesNotExist());
	}

	@Test
	void unCierrePosteriorPasaASerElPuntoDePartida() throws Exception {
		cargar("2025-12-08", 1000.0, 2000.0, 300.0).andExpect(status().isOk());
		mockMvc.perform(post("/cierrecaja").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"mes\":\"2025-12-01\",\"efectivo\":7.0,\"banco\":8.0,\"mercadopago\":9.0,\"dolares\":0.0}"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/cierrecaja").header("Authorization", "Bearer " + token).param("mes", "2026-01"))
				.andExpect(jsonPath("$.cierreBase").value("2025-12"))
				.andExpect(jsonPath("$.saldoInicialFecha").doesNotExist())
				.andExpect(jsonPath("$.cuentas[0].saldoInicial").value(7.0));
	}

	@Test
	void volverACargarLaMismaFechaLaCorrige() throws Exception {
		cargar("2025-12-08", 1000.0, 2000.0, 300.0).andExpect(status().isOk());
		cargar("2025-12-08", 1100.0, 2000.0, 300.0).andExpect(status().isOk());
		mockMvc.perform(get("/caja/saldoinicial").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].efectivo").value(1100.0))
				.andExpect(jsonPath("$[0].fecha").value("2025-12-08"));
	}

	@Test
	void lasTresCuentasSonObligatorias() throws Exception {
		mockMvc.perform(post("/caja/saldoinicial").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"2025-12-08\",\"efectivo\":1000.0,\"banco\":2000.0}"))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/caja/saldoinicial").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"efectivo\":1.0,\"banco\":2.0,\"mercadopago\":3.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unVendedorNoPuedeCargarSaldoInicial() throws Exception {
		mockMvc.perform(post("/caja/saldoinicial").header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"2025-12-08\",\"efectivo\":1.0,\"banco\":2.0,\"mercadopago\":3.0}"))
				.andExpect(status().isForbidden());
	}

	private ResultActions cargar(String fecha, double efectivo, double banco, double mp) throws Exception {
		return mockMvc.perform(post("/caja/saldoinicial").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"" + fecha + "\",\"efectivo\":" + efectivo + ",\"banco\":" + banco
						+ ",\"mercadopago\":" + mp + "}"));
	}

	private String json(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req) throws Exception {
		return mockMvc.perform(req.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
	}

	private double numero(String json, String path) {
		return ((Number) JsonPath.read(json, path)).doubleValue();
	}
}
