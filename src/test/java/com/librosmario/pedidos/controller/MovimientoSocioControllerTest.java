package com.librosmario.pedidos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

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

import com.librosmario.pedidos.repository.MovimientoSocioRepository;
import com.librosmario.pedidos.security.JwtTokenProvider;

/**
 * Natalia retiro 1.800.000 y compenso 1.000.000: saldo -800.000. Gabriel aporto 297.850,65.
 * Sergio no tiene movimientos.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class MovimientoSocioControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthenticationManager authenticationManager;

	@Autowired
	private JwtTokenProvider tokenProvider;

	@Autowired
	private MovimientoSocioRepository repository;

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

	private String movimiento(String fecha, String socio, String tipo, double monto) {
		return "{\"fecha\":\"" + fecha + "\",\"socio\":\"" + socio + "\",\"tipo\":\"" + tipo
				+ "\",\"monto\":" + monto + ",\"detalle\":\"test\"}";
	}

	/** Retiro y aporte son los dos tipos que mueven la caja, asi que son los unicos que piden medio de pago. */
	private String movimientoDeCaja(String fecha, String socio, String tipo, double monto, String medioPago) {
		return "{\"fecha\":\"" + fecha + "\",\"socio\":\"" + socio + "\",\"tipo\":\"" + tipo
				+ "\",\"monto\":" + monto + ",\"medioPago\":\"" + medioPago + "\",\"detalle\":\"test\"}";
	}

	@Test
	void getAllSinFiltroTraeTodo() throws Exception {
		mockMvc.perform(get("/movimientossocio").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3));
	}

	@Test
	void filtraPorSocio() throws Exception {
		mockMvc.perform(get("/movimientossocio")
				.header("Authorization", "Bearer " + token).param("socio", "NATALIA"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	void filtraPorRangoDeFechas() throws Exception {
		mockMvc.perform(get("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].socio").value("GABRIEL"));
	}

	@Test
	void ordenaPorFechaDescendente() throws Exception {
		mockMvc.perform(get("/movimientossocio").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[0].socio").value("GABRIEL"));
	}

	/** Con 00:00 quedaba ultimo en el detalle de Caja, debajo de ventas hechas mucho antes. */
	@Test
	void unRetiroDeHoyLlevaLaHoraEnQueSeCarga() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"items\":[{\"isbn\":\"1\",\"libro\":\"Libro\","
						+ "\"cantidad\":1,\"precio\":1000.0}]}"))
				.andExpect(status().isCreated());
		Thread.sleep(5);
		String hoy = LocalDate.now().toString();
		Date antes = new Date();
		int id = retirar(hoy);

		Date fecha = repository.findById(id).orElseThrow().getFecha();
		assertFalse(fecha.before(antes), "tiene que llevar la hora de la carga: " + fecha);
		assertFalse(fecha.after(new Date()));
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].origen").value("SOCIO"))
				.andExpect(jsonPath("$[0].origenId").value(id));
		// La pantalla de Socios tambien tiene que encontrarlo: antes cortaba a las 00:00 de "hasta".
		mockMvc.perform(get("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + id + ")]").isNotEmpty());
	}

	/** De otro dia no se sabe la hora: no se le inventa la de la carga. */
	@Test
	void unRetiroDeOtroDiaQuedaSinHora() throws Exception {
		LocalDate ayer = LocalDate.now().minusDays(1);
		Date fecha = repository.findById(retirar(ayer.toString())).orElseThrow().getFecha();
		assertEquals(ayer.atStartOfDay(ZoneId.systemDefault()).toInstant(), Instant.ofEpochMilli(fecha.getTime()));
	}

	private int retirar(String fecha) throws Exception {
		return JsonPath.read(mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimientoDeCaja(fecha, "NATALIA", "RETIRO", 500.0, "EFECTIVO")))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	// --- Saldos ---

	@Test
	void calculaElSaldoDeCadaSocio() throws Exception {
		mockMvc.perform(get("/movimientossocio/saldos").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.socio == 'NATALIA')].saldo").value(-800000.0))
				.andExpect(jsonPath("$[?(@.socio == 'GABRIEL')].saldo").value(297850.65));
	}

	/** Sin movimientos igual tiene que aparecer, en cero: si no, no se lo puede elegir para cargarle algo. */
	@Test
	void unSocioSinMovimientosApareceEnCero() throws Exception {
		mockMvc.perform(get("/movimientossocio/saldos").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.socio == 'SERGIO')].saldo").value(0.0));
	}

	// --- Alta: el signo lo decide el tipo, no quien lo tipea ---

	@Test
	void unRetiroSeGuardaEnNegativoAunqueSeMandePositivo() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimientoDeCaja("2025-12-10", "SERGIO", "RETIRO", 50000.0, "EFECTIVO")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.monto").value(-50000.0))
				.andExpect(jsonPath("$.medioPago").value("EFECTIVO"));
	}

	@Test
	void unAporteSeGuardaEnPositivo() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimientoDeCaja("2025-12-10", "SERGIO", "APORTE", 50000.0, "TRANSFERENCIA_BBVA")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.monto").value(50000.0))
				.andExpect(jsonPath("$.medioPago").value("TRANSFERENCIA_BBVA"));
	}

	@Test
	void unRetiroSinMedioDePagoEsRechazado() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-10", "SERGIO", "RETIRO", 50000.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unaCompensacionNoNecesitaMedioDePago() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-10", "SERGIO", "COMPENSACION", 50000.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.medioPago").doesNotExist());
	}

	@Test
	void unaCompensacionAfectaElSaldoDespuesDeCrearla() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "NATALIA", "COMPENSACION", 800000.0)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/movimientossocio/saldos").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.socio == 'NATALIA')].saldo").value(0.0));
	}

	@Test
	void guardaLaContraparteDeUnPagoPorCuentaDe() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"2025-12-10\",\"socio\":\"GABRIEL\",\"tipo\":\"PAGO_POR_CUENTA_DE\","
						+ "\"monto\":15000.0,\"contraparte\":\"NATALIA\",\"detalle\":\"pago kinesio\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.monto").value(15000.0))
				.andExpect(jsonPath("$.contraparte").value("NATALIA"));
	}

	// --- Validacion: 400, no 500 ---

	@Test
	void socioInvalidoEsRechazado() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-10", "MARTA", "APORTE", 1000.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void tipoInvalidoEsRechazado() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-10", "SERGIO", "PRESTAMO", 1000.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void montoCeroEsRechazado() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-10", "SERGIO", "APORTE", 0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void sinFechaEsRechazado() throws Exception {
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"socio\":\"SERGIO\",\"tipo\":\"APORTE\",\"monto\":1000.0}"))
				.andExpect(status().isBadRequest());
	}

	// --- Baja ---

	@Test
	void borraUnMovimiento() throws Exception {
		mockMvc.perform(delete("/movimientossocio/1").header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/movimientossocio/1").header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	/** Borrar el retiro deja a Natalia solo con la compensacion: saldo positivo. */
	@Test
	void elSaldoSeActualizaAlBorrar() throws Exception {
		mockMvc.perform(delete("/movimientossocio/1").header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/movimientossocio/saldos").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.socio == 'NATALIA')].saldo").value(1000000.0));
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/movimientossocio")).andExpect(status().isUnauthorized());
	}

	// --- Rol contable ------------------------------------------------------------------------

	/** is4xxClientError() y no un codigo fijo: MockMvc da 403 para un rechazo de method security. */
	@Test
	void unVendedorNoPuedeVerMovimientosDeSocios() throws Exception {
		mockMvc.perform(get("/movimientossocio").header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().is4xxClientError());
	}

	@Test
	void unContadorSiPuedeVerMovimientosDeSocios() throws Exception {
		mockMvc.perform(get("/movimientossocio").header("Authorization", "Bearer " + contadorToken))
				.andExpect(status().isOk());
	}
}
