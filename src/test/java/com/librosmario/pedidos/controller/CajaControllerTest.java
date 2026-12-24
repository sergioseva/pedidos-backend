package com.librosmario.pedidos.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

import com.librosmario.pedidos.repository.MovimientoCajaRepository;
import com.librosmario.pedidos.security.JwtTokenProvider;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class CajaControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthenticationManager authenticationManager;

	@Autowired
	private JwtTokenProvider tokenProvider;

	@Autowired
	private MovimientoCajaRepository repository;

	private String token;
	/** Solo ROLE_USER (sin admin ni contable): tiene que quedar afuera de todo Contabilidad. */
	private String vendedorToken;
	/** Solo ROLE_CONTABLE (sin admin): tiene que poder entrar a Contabilidad igual que un admin. */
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

	private String movimiento(String fecha, String medioPago, String tipo, double monto) {
		return "{\"fecha\":\"" + fecha + "\",\"medioPago\":\"" + medioPago + "\",\"tipo\":\"" + tipo
				+ "\",\"monto\":" + monto + ",\"detalle\":\"test\"}";
	}

	// --- alta ----------------------------------------------------------------------------

	@Test
	void creaUnIngreso() throws Exception {
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "EFECTIVO", "INGRESO", 1000.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.monto").value(1000.0))
				.andExpect(jsonPath("$.id").isNumber());
	}

	/** Con 00:00 quedaba ultimo en el detalle, debajo de ventas hechas mucho antes. */
	@Test
	void unMovimientoDeHoyLlevaLaHoraEnQueSeCarga() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"items\":[{\"isbn\":\"1\",\"libro\":\"Libro\","
						+ "\"cantidad\":1,\"precio\":1000.0}]}"))
				.andExpect(status().isCreated());
		Thread.sleep(5);
		String hoy = LocalDate.now().toString();
		Date antes = new Date();
		int id = crear(hoy);

		Date fecha = repository.findById(id).orElseThrow().getFecha();
		assertFalse(fecha.before(antes), "tiene que llevar la hora de la carga: " + fecha);
		assertFalse(fecha.after(new Date()));
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].origen").value("MANUAL"))
				.andExpect(jsonPath("$[0].origenId").value(id));
		// La lista para borrar tambien tiene que encontrarlo: antes cortaba a las 00:00 de "hasta".
		mockMvc.perform(get("/caja")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + id + ")]").isNotEmpty());
	}

	/** De otro dia no se sabe la hora: no se le inventa la de la carga. */
	@Test
	void unMovimientoDeOtroDiaQuedaSinHora() throws Exception {
		LocalDate ayer = LocalDate.now().minusDays(1);
		Date fecha = repository.findById(crear(ayer.toString())).orElseThrow().getFecha();
		assertEquals(ayer.atStartOfDay(ZoneId.systemDefault()).toInstant(), Instant.ofEpochMilli(fecha.getTime()));
	}

	private int crear(String fecha) throws Exception {
		return JsonPath.read(mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento(fecha, "EFECTIVO", "EGRESO", 500.0)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString(), "$.id");
	}

	/** El operador siempre carga un monto positivo; el signo lo pone el tipo. */
	@Test
	void unEgresoSeGuardaEnNegativo() throws Exception {
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "EFECTIVO", "EGRESO", 500.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.monto").value(-500.0));
	}

	@Test
	void rechazaSinFecha() throws Exception {
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"tipo\":\"INGRESO\",\"monto\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rechazaMedioPagoInvalido() throws Exception {
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "CHEQUE", "INGRESO", 100.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rechazaTipoInvalido() throws Exception {
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "EFECTIVO", "AJUSTE", 100.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void rechazaMontoCeroONegativo() throws Exception {
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "EFECTIVO", "INGRESO", 0.0)))
				.andExpect(status().isBadRequest());
	}

	// --- busqueda --------------------------------------------------------------------------

	@Test
	void buscaFiltrandoPorMedioPago() throws Exception {
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "EFECTIVO", "INGRESO", 100.0)))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "TARJETA_CREDITO", "INGRESO", 200.0)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/caja")
				.header("Authorization", "Bearer " + token).param("medioPago", "TARJETA_CREDITO"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].monto").value(200.0));
	}

	// --- borrado ---------------------------------------------------------------------------

	@Test
	void borraUnMovimiento() throws Exception {
		String response = mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento("2025-12-15", "EFECTIVO", "INGRESO", 100.0)))
				.andReturn().getResponse().getContentAsString();
		int id = Integer.parseInt(response.replaceAll(".*\"id\":(\\d+).*", "$1"));

		mockMvc.perform(delete("/caja/" + id)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/caja/" + id)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	@Test
	void borrarUnMovimientoInexistenteEsRechazado() throws Exception {
		mockMvc.perform(delete("/caja/999999")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	// --- resumen ---------------------------------------------------------------------------

	/**
	 * El resumen combina lo vendido de mostrador (calculado, nunca guardado) con lo cargado a
	 * mano, agrupado por medio de pago.
	 */
	@Test
	void elResumenCombinaVentasYMovimientosManualesPorMedio() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"items\":[{\"isbn\":\"1\",\"libro\":\"Libro\","
						+ "\"cantidad\":1,\"precio\":1000.0}]}"))
				.andExpect(status().isCreated());

		String hoy = LocalDate.now().toString();
		mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento(hoy, "EFECTIVO", "INGRESO", 500.0)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].ventas").value(1000.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].consignacion").value(0.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].manual").value(500.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].total").value(1500.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TARJETA_CREDITO')].total").value(0.0));
	}

	/**
	 * Cuando un comercio paga una consignacion, ese cobro tiene que sumar al resumen de Caja por
	 * el mismo medio de pago que usan las ventas -- no es una venta de mostrador, pero es la
	 * misma plata real entrando a la caja.
	 */
	@Test
	void elResumenIncluyeLoCobradoDeConsignacion() throws Exception {
		mockMvc.perform(post("/remitos/consignacion/liquidar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"registrarPago\":true,\"medioPago\":\"TRANSFERENCIA_MERCADOPAGO\","
						+ "\"lineas\":[{\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\","
						+ "\"precio\":1000.0,\"cantidadVendida\":2,\"cantidadDevuelta\":0}]}"))
				.andExpect(status().isCreated());

		String hoy = LocalDate.now().toString();
		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				// Comercio 1 tiene 20% de comision: 2 x 1000 de tapa, neto 1600.
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].consignacion").value(1600.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].total").value(1600.0));
	}

	/**
	 * Un retiro resta de la caja y un aporte suma, por el medio con el que se movio -- misma
	 * logica que ventas y consignacion, pero con el signo que ya trae el movimiento de socio.
	 */
	@Test
	void elResumenIncluyeRetirosYAportesDeSociosPorMedio() throws Exception {
		String hoy = LocalDate.now().toString();
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"" + hoy + "\",\"socio\":\"SERGIO\",\"tipo\":\"RETIRO\","
						+ "\"monto\":300.0,\"medioPago\":\"EFECTIVO\",\"detalle\":\"test\"}"))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"" + hoy + "\",\"socio\":\"GABRIEL\",\"tipo\":\"APORTE\","
						+ "\"monto\":1000.0,\"medioPago\":\"EFECTIVO\",\"detalle\":\"test\"}"))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].socios").value(700.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].total").value(700.0));
	}

	/**
	 * Pagar una factura (de cualquiera de los dos tipos) es plata que sale de caja por un medio
	 * en particular, igual que un retiro de socio -- entra negativa en la columna "facturas".
	 */
	@Test
	void elResumenRestaLasFacturasPagadasPorMedio() throws Exception {
		String hoy = LocalDate.now().toString();
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"FC-CAJA-1\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":400.0}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", hoy).param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].facturas").value(-400.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].total").value(-400.0));
	}

	/**
	 * Una nota de credito aplicada a una factura pagada en efectivo: por efectivo salio el monto
	 * menos la nota, no el monto completo (el reclamo con las de cuspide).
	 */
	@Test
	void unaNotaDeCreditoAplicadaRestaMenosDeLaCaja() throws Exception {
		String hoy = LocalDate.now().toString();
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"FC-CAJA-NC\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":1000.0}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", hoy).param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());
		String nc = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"NC-CAJA\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":300.0,\"notaCredito\":true}"))
				.andReturn().getResponse().getContentAsString();
		int notaId = ((Number) JsonPath.read(nc, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk());

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].facturas").value(-700.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].total").value(-700.0));
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].monto").value(-700.0))
				.andExpect(jsonPath("$[0].descripcion").value(org.hamcrest.Matchers.containsString("NC-CAJA")));
	}

	/** Saldada con notas de credito: no salio plata, Caja no la muestra ni la resta. */
	@Test
	void unaFacturaSaldadaConNotasNoApareceEnCaja() throws Exception {
		String hoy = LocalDate.now().toString();
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"FC-CAJA-SALDADA\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":400.0}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		String nc = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"NC-CAJA-SALDA\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":400.0,\"notaCredito\":true}"))
				.andReturn().getResponse().getContentAsString();
		int notaId = ((Number) JsonPath.read(nc, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk());
		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token).param("fechaPago", hoy))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].facturas").value(0.0));
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$.length()").value(0));
	}

	private int crearGasto(String fecha, String medioPago, double monto) throws Exception {
		String g = mockMvc.perform(post("/gastos")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"" + fecha + "\",\"categoria\":\"ALQUILER\",\"monto\":" + monto
						+ ",\"detalle\":\"Local\",\"medioPago\":\"" + medioPago + "\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(g, "$.id")).intValue();
	}

	/** Un gasto resta del medio del que salio la plata, y de ningun otro. */
	@Test
	void elResumenRestaLosGastosPorMedio() throws Exception {
		String hoy = LocalDate.now().toString();
		crearGasto(hoy, "TRANSFERENCIA_MERCADOPAGO", 700.0);

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].gastos").value(-700.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].total").value(-700.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].gastos").value(0.0));
	}

	/**
	 * Pagar una factura de COMPRA genera un gasto de mercaderia, pero esa plata ya sale por la
	 * columna de facturas: si el gasto se restara tambien, el pago contaria dos veces.
	 */
	@Test
	void elGastoQueGeneraUnaFacturaNoSeRestaDosVeces() throws Exception {
		String hoy = LocalDate.now().toString();
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"FC-CAJA-3\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":400.0}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", hoy).param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].gastos").value(0.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].total").value(-400.0));
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].origen").value("FACTURA"));

		// Y editar ese gasto (por ejemplo, el detalle) no le pide medio ni le deja poner uno.
		String gastos = mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andReturn().getResponse().getContentAsString();
		int gastoId = ((Number) JsonPath.read(gastos, "$[0].id")).intValue();
		mockMvc.perform(put("/gastos/" + gastoId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"" + hoy + "\",\"categoria\":\"MERCADERIA\",\"monto\":400.0,"
						+ "\"detalle\":\"otro\",\"medioPago\":\"EFECTIVO\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.medioPago").doesNotExist())
				.andExpect(jsonPath("$.facturaId").value(facturaId));
		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].total").value(-400.0));
	}

	/** El detalle lista el gasto con su medio, en negativo, y con el id para abrirlo. */
	@Test
	void elDetalleListaElGasto() throws Exception {
		String hoy = LocalDate.now().toString();
		int gastoId = crearGasto(hoy, "TRANSFERENCIA_BBVA", 900.0);

		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.origen == 'GASTO')].monto").value(-900.0))
				.andExpect(jsonPath("$[?(@.origen == 'GASTO')].medioPago").value("TRANSFERENCIA_BBVA"))
				.andExpect(jsonPath("$[?(@.origen == 'GASTO')].descripcion").value("Gasto alquiler - Local"))
				.andExpect(jsonPath("$[?(@.origen == 'GASTO')].origenId").value(gastoId));
	}

	/**
	 * Un gasto viejo sin medio (los de data.sql, como los anteriores a V26) aparece en el detalle
	 * sin medio, para que la pantalla avise, pero no resta de ninguna cuenta en el resumen.
	 */
	@Test
	void unGastoSinMedioApareceEnElDetallePeroNoEnElResumen() throws Exception {
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-08").param("fechaHasta", "2025-12-08"))
				.andExpect(jsonPath("$[?(@.origen == 'GASTO')].monto").value(-192400.0))
				.andExpect(jsonPath("$[?(@.origen == 'GASTO')].medioPago").value(org.hamcrest.Matchers.contains((Object) null)));
		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-08").param("fechaHasta", "2025-12-08"))
				.andExpect(jsonPath("$[*].gastos", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(0.0))));
	}

	// --- detalle ---------------------------------------------------------------------------

	/** El detalle lista uno por uno los movimientos que el resumen agrupa. */
	@Test
	void elDetalleListaLaVentaElCobroDeConsignacionYLoManual() throws Exception {
		String v = mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"items\":[{\"isbn\":\"1\",\"libro\":\"Libro\","
						+ "\"cantidad\":1,\"precio\":1000.0}]}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int ventaId = ((Number) JsonPath.read(v, "$.id")).intValue();

		String liquidacion = mockMvc.perform(post("/remitos/consignacion/liquidar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"registrarPago\":true,\"medioPago\":\"TRANSFERENCIA_MERCADOPAGO\","
						+ "\"lineas\":[{\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\","
						+ "\"precio\":1000.0,\"cantidadVendida\":2,\"cantidadDevuelta\":0}]}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int remitoVentaId = ((Number) JsonPath.read(liquidacion, "$.remitoVentaId")).intValue();

		String hoy = LocalDate.now().toString();
		String ms = mockMvc.perform(post("/movimientossocio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"" + hoy + "\",\"socio\":\"SERGIO\",\"tipo\":\"RETIRO\","
						+ "\"monto\":300.0,\"medioPago\":\"EFECTIVO\",\"detalle\":\"test\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int movimientoSocioId = ((Number) JsonPath.read(ms, "$.id")).intValue();
		String mc = mockMvc.perform(post("/caja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(movimiento(hoy, "EFECTIVO", "INGRESO", 500.0)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int movimientoCajaId = ((Number) JsonPath.read(mc, "$.id")).intValue();

		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(4))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA')].monto").value(1000.0))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA')].medioPago").value("EFECTIVO"))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA')].origenId").value(ventaId))
				.andExpect(jsonPath("$[?(@.origen == 'CONSIGNACION')].monto").value(1600.0))
				.andExpect(jsonPath("$[?(@.origen == 'CONSIGNACION')].descripcion")
						.value("Cobro consignacion - Hotel Costa Azul"))
				.andExpect(jsonPath("$[?(@.origen == 'CONSIGNACION')].origenId").value(remitoVentaId))
				.andExpect(jsonPath("$[?(@.origen == 'SOCIO')].monto").value(-300.0))
				.andExpect(jsonPath("$[?(@.origen == 'SOCIO')].descripcion").value("Retiro - SERGIO"))
				.andExpect(jsonPath("$[?(@.origen == 'SOCIO')].origenId").value(movimientoSocioId))
				.andExpect(jsonPath("$[?(@.origen == 'MANUAL')].monto").value(500.0))
				.andExpect(jsonPath("$[?(@.origen == 'MANUAL')].descripcion").value("test"))
				.andExpect(jsonPath("$[?(@.origen == 'MANUAL')].origenId").value(movimientoCajaId));
	}

	/** Pagar una factura tiene que verse en el detalle igual que cualquier otra salida de caja. */
	@Test
	void elDetalleListaLaFacturaPagada() throws Exception {
		String hoy = LocalDate.now().toString();
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"FC-CAJA-2\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":250.0}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", hoy).param("medioPago", "TARJETA_DEBITO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.origen == 'FACTURA')].monto").value(-250.0))
				.andExpect(jsonPath("$[?(@.origen == 'FACTURA')].medioPago").value("TARJETA_DEBITO"))
				.andExpect(jsonPath("$[?(@.origen == 'FACTURA')].descripcion")
						.value("Pago factura FC-CAJA-2 - Distribuidora test"))
				.andExpect(jsonPath("$[?(@.origen == 'FACTURA')].origenId").value(facturaId));
	}

	@Test
	void elDetalleRequiereAmbasFechas() throws Exception {
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", LocalDate.now().toString()))
				.andExpect(status().isBadRequest());
	}

	@Test
	void elResumenRequiereAmbasFechas() throws Exception {
		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", LocalDate.now().toString()))
				.andExpect(status().isBadRequest());
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/caja")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/caja/resumen")).andExpect(status().isUnauthorized());
	}

	// --- Rol contable ------------------------------------------------------------------------

	/**
	 * El reclamo real: sin el rol contable (ni admin), ni siquiera por API se puede ver Caja.
	 * is4xxClientError() y no un codigo fijo: MockMvc reporta 403 para un rechazo de method
	 * security, pero el servidor real responde 401 (mismo motivo que VentaControllerTest).
	 */
	@Test
	void unVendedorNoPuedeVerCaja() throws Exception {
		mockMvc.perform(get("/caja").header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().is4xxClientError());
	}

	/** Un contador (sin ser admin) tiene que poder ver Caja igual que un admin. */
	@Test
	void unContadorSiPuedeVerCaja() throws Exception {
		mockMvc.perform(get("/caja").header("Authorization", "Bearer " + contadorToken))
				.andExpect(status().isOk());
	}

	/**
	 * El saldo de cada cuenta no depende del rango elegido: el saldo final de un periodo es el
	 * inicial del dia siguiente, se mire el mes entero o partido en dos.
	 */
	@Test
	void elSaldoNoDependeDelRangoElegido() throws Exception {
		mockMvc.perform(post("/cierrecaja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"mes\":\"2025-11-01\",\"efectivo\":1000.0,\"banco\":2000.0,\"mercadopago\":300.0,\"dolares\":0.0}"))
				.andExpect(status().isOk());

		String mes = saldos("2025-12-01", "2025-12-31");
		String primera = saldos("2025-12-01", "2025-12-10");
		String segunda = saldos("2025-12-11", "2025-12-31");
		for (int i = 0; i < 3; i++) {
			double finalPrimera = numero(primera, "$.cuentas[" + i + "].saldoFinal");
			org.junit.jupiter.api.Assertions.assertEquals(finalPrimera, numero(segunda, "$.cuentas[" + i + "].saldoInicial"), 0.001);
			org.junit.jupiter.api.Assertions.assertEquals(numero(mes, "$.cuentas[" + i + "].saldoFinal"),
					numero(segunda, "$.cuentas[" + i + "].saldoFinal"), 0.001);
		}
		org.junit.jupiter.api.Assertions.assertEquals("2025-11", JsonPath.read(mes, "$.cierreBase"));
		org.junit.jupiter.api.Assertions.assertEquals(1000.0, numero(mes, "$.cuentas[0].saldoInicial"), 0.001);
	}

	@Test
	void sinCierreAnteriorLosSaldosVienenVacios() throws Exception {
		mockMvc.perform(get("/caja/saldos")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-01").param("fechaHasta", "2025-12-31"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.cierreBase").doesNotExist())
				.andExpect(jsonPath("$.cuentas[0].saldoFinal").doesNotExist())
				.andExpect(jsonPath("$.cuentas[0].movimientos").exists());
	}

	@Test
	void losSaldosRechazanUnRangoAlReves() throws Exception {
		mockMvc.perform(get("/caja/saldos")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", "2025-12-10").param("fechaHasta", "2025-12-01"))
				.andExpect(status().isBadRequest());
	}

	private String saldos(String desde, String hasta) throws Exception {
		return mockMvc.perform(get("/caja/saldos")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", desde).param("fechaHasta", hasta))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
	}

	private double numero(String json, String path) {
		return ((Number) JsonPath.read(json, path)).doubleValue();
	}
}
