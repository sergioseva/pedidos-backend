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
 * Noviembre tiene SUELDOS (850000) y ALQUILER (420000). Diciembre tiene SUELDOS (870000),
 * SERVICIOS (192400) y FLETES (58200).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class GastoControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthenticationManager authenticationManager;

	@Autowired
	private JwtTokenProvider tokenProvider;

	private String token;
	private String vendedorToken;
	private String contadorToken;

	@BeforeEach
	void setUp() {
		token = tokenFor("test");
		vendedorToken = tokenFor("vendedor");
		contadorToken = tokenFor("contador");
	}

	private String tokenFor(String username) {
		Authentication auth = authenticationManager.authenticate(
				new UsernamePasswordAuthenticationToken(username, "12345678"));
		return tokenProvider.generateToken(auth);
	}

	private String gasto(String fecha, String categoria, double monto) {
		return gasto(fecha, categoria, monto, "EFECTIVO");
	}

	private String gasto(String fecha, String categoria, double monto, String medioPago) {
		return "{\"fecha\":\"" + fecha + "\",\"categoria\":\"" + categoria + "\",\"monto\":" + monto
				+ ",\"detalle\":\"test\""
				+ (medioPago == null ? "" : ",\"medioPago\":\"" + medioPago + "\"") + "}";
	}

	@Test
	void getAllSinFiltroTraeTodo() throws Exception {
		mockMvc.perform(get("/gastos").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(5));
	}

	@Test
	void filtraPorRangoDeFechas() throws Exception {
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3))
				.andExpect(jsonPath("$[?(@.categoria == 'SUELDOS')].monto").value(870000.0));
	}

	@Test
	void filtraPorCategoria() throws Exception {
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token)
				.param("categoria", "SUELDOS"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void combinaRangoYCategoria() throws Exception {
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-11-01").param("fechaHasta", "2025-11-30")
				.param("categoria", "SUELDOS"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].monto").value(850000.0));
	}

	@Test
	void ordenaPorFechaDescendente() throws Exception {
		mockMvc.perform(get("/gastos").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[0].detalle").value("Envio de pedidos a Buenos Aires"));
	}

	@Test
	void getByIdInexistenteDevuelve404() throws Exception {
		mockMvc.perform(get("/gastos/999").header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	@Test
	void creaUnGasto() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-12-15", "INSUMOS", 19800.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.categoria").value("INSUMOS"))
				.andExpect(jsonPath("$.monto").value(19800.0))
				.andExpect(jsonPath("$.medioPago").value("EFECTIVO"))
				.andExpect(jsonPath("$.id").isNumber());
	}

	/**
	 * La fecha que manda la pantalla es un dia, no un instante: tomada como medianoche UTC, en
	 * Argentina quedaba en el dia anterior y un gasto del 1ro caia en el mes de antes.
	 */
	@Test
	void unGastoDelPrimeroDelMesQuedaEnEseMes() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2026-01-01", "OTROS", 1234.0)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2026-01-01").param("fechaHasta", "2026-01-31"))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].monto").value(1234.0));
	}

	/** Sin medio el gasto no descontaria de ninguna cuenta en Caja. */
	@Test
	void sinMedioDePagoEsRechazado() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-12-15", "INSUMOS", 1000.0, null)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void medioDePagoInvalidoEsRechazado() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-12-15", "INSUMOS", 1000.0, "BITCOIN")))
				.andExpect(status().isBadRequest());
	}

	/** Solo el pago de una factura marca un gasto como suyo: desde la API no se puede. */
	@Test
	void unGastoCargadoAManoNuncaQuedaComoDeFactura() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"2025-12-15\",\"categoria\":\"OTROS\",\"monto\":1000.0,"
						+ "\"medioPago\":\"EFECTIVO\",\"facturaId\":1}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.facturaId").doesNotExist());
	}

	/**
	 * Un gasto viejo sin medio (data.sql, como los anteriores a V26) se corrige editandolo: el
	 * update tiene que guardar el medio elegido.
	 */
	@Test
	void editarUnGastoViejoLeAsignaElMedio() throws Exception {
		mockMvc.perform(put("/gastos/2")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-11-10", "ALQUILER", 420000.0, "TRANSFERENCIA_BBVA")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.medioPago").value("TRANSFERENCIA_BBVA"));
	}

	@Test
	void actualizaUnGasto() throws Exception {
		mockMvc.perform(put("/gastos/1")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-11-05", "SUELDOS", 900000.0)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.monto").value(900000.0));
	}

	@Test
	void borraUnGasto() throws Exception {
		mockMvc.perform(delete("/gastos/1").header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/gastos/1").header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	// --- Validacion: 400, no 500 ---

	@Test
	void montoCeroEsRechazado() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-12-15", "INSUMOS", 0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void montoNegativoEsRechazado() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-12-15", "INSUMOS", -100.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void categoriaInvalidaEsRechazada() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-12-15", "VIAJES", 1000.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void sinFechaEsRechazado() throws Exception {
		mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"categoria\":\"OTROS\",\"monto\":1000.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unUpdateInvalidoNoPisaElGastoExistente() throws Exception {
		mockMvc.perform(put("/gastos/1")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(gasto("2025-11-05", "SUELDOS", -1.0)))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/gastos/1").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.monto").value(850000.0));
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/gastos")).andExpect(status().isUnauthorized());
	}

	// --- Rol contable ------------------------------------------------------------------------

	/** is4xxClientError() y no un codigo fijo: MockMvc da 403 para un rechazo de method security. */
	@Test
	void unVendedorNoPuedeVerGastos() throws Exception {
		mockMvc.perform(get("/gastos").header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().is4xxClientError());
	}

	@Test
	void unContadorSiPuedeVerGastos() throws Exception {
		mockMvc.perform(get("/gastos").header("Authorization", "Bearer " + contadorToken))
				.andExpect(status().isOk());
	}
}
