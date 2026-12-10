package com.librosmario.pedidos.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.YearMonth;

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

import com.jayway.jsonpath.JsonPath;
import com.librosmario.pedidos.security.JwtTokenProvider;

/**
 * La seña de un pedido es plata que entra a Caja el dia del pedido, por el medio que se eligio. La
 * venta con la que el cliente retira ese pedido la descuenta: en Caja entra solo el resto, y el
 * ticket (lo vendido) sigue siendo el precio completo.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class SeniaPedidoTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AuthenticationManager authenticationManager;

	@Autowired
	private JwtTokenProvider tokenProvider;

	@Autowired
	private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

	private String token;
	private String vendedorToken;
	private String hoy;

	@BeforeEach
	void setUp() {
		token = tokenFor("test");
		vendedorToken = tokenFor("vendedor");
		hoy = LocalDate.now().toString();
	}

	private String tokenFor(String username) {
		Authentication auth = authenticationManager.authenticate(
				new UsernamePasswordAuthenticationToken(username, "12345678"));
		return tokenProvider.generateToken(auth);
	}

	private String pedido(double senia, String medioPago) {
		String medio = medioPago == null ? "" : ",\"medioPago\":\"" + medioPago + "\"";
		return "{\"cliente\":{\"id\":2},\"adomicilio\":false,\"total\":20000,\"senia\":" + senia + medio
				+ ",\"pedidoItems\":[{\"libro\":\"Libro Señado\",\"cantidad\":1,\"autor\":\"A\","
				+ "\"pedidoAeditorial\":{\"id\":1}}]}";
	}

	private int crearPedido(double senia, String medioPago) throws Exception {
		String resp = mockMvc.perform(post("/pedidos")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(pedido(senia, medioPago)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(resp, "$.id");
	}

	private String venta(String medioPago, Integer pedidoId, double precio) {
		String pedido = pedidoId == null ? "" : "\"pedidoId\":" + pedidoId + ",";
		return "{\"medioPago\":\"" + medioPago + "\"," + pedido + "\"items\":[{\"isbn\":\"1\","
				+ "\"libro\":\"Libro Señado\",\"cantidad\":1,\"precio\":" + precio + "}]}";
	}

	// --- pedido ----------------------------------------------------------------------------

	@Test
	void unaSeniaSinMedioDePagoEsRechazada() throws Exception {
		mockMvc.perform(post("/pedidos")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(pedido(5000, null)))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/pedidos")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(pedido(5000, "CHEQUE")))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unaSeniaMayorQueElTotalEsRechazada() throws Exception {
		mockMvc.perform(post("/pedidos")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(pedido(25000, "EFECTIVO")))
				.andExpect(status().isBadRequest());
	}

	@Test
	void sinSeniaElMedioSeDescarta() throws Exception {
		mockMvc.perform(post("/pedidos")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(pedido(0, "EFECTIVO")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.medioPago").doesNotExist());
	}

	// --- caja ------------------------------------------------------------------------------

	@Test
	void laSeniaEntraEnCajaPorSuMedio() throws Exception {
		int id = crearPedido(5000, "TRANSFERENCIA_MERCADOPAGO");

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].senias").value(5000.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].total").value(5000.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].senias").value(0.0));

		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.origen == 'SENIA')].monto").value(5000.0))
				.andExpect(jsonPath("$[?(@.origen == 'SENIA')].origenId").value(id))
				.andExpect(jsonPath("$[?(@.origen == 'SENIA')].descripcion",
						org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.startsWith("Seña pedido #" + id))));
	}

	/**
	 * El caso entero: seña de 5000 por Mercado Pago, el cliente retira y paga 15000 en efectivo
	 * sobre un ticket de 20000. Caja: 5000 en MP y 15000 en efectivo -- no 25000.
	 */
	@Test
	void laVentaQueRetiraElPedidoDescuentaLaSenia() throws Exception {
		// El saldo calculado arranca de lo contado en el cierre anterior: sin uno no hay saldo.
		mockMvc.perform(post("/cierrecaja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"mes\":\"" + YearMonth.now().minusMonths(1) + "\",\"efectivo\":0.0,\"banco\":0.0,\"mercadopago\":0.0,\"dolares\":0.0}"))
				.andExpect(status().isOk());
		double saldoAntes = saldoTeoricoDelMes();
		int id = crearPedido(5000, "TRANSFERENCIA_MERCADOPAGO");

		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(venta("EFECTIVO", id, 20000)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(20000.0))
				.andExpect(jsonPath("$.senia").value(5000.0))
				.andExpect(jsonPath("$.pedidoId").value(id))
				// Sin cliente en la venta, toma el del pedido.
				.andExpect(jsonPath("$.cliente.id").value(2));

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].ventas").value(15000.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].senias").value(5000.0));

		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.origen == 'VENTA')].monto").value(15000.0));

		// Lo vendido sigue siendo el ticket completo.
		mockMvc.perform(get("/ventas/estadisticas/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.total").value(20000.0));

		// Cierre de caja: la plata real que entro en el mes son los mismos 20000, no 25000.
		org.junit.jupiter.api.Assertions.assertEquals(saldoAntes + 20000, saldoTeoricoDelMes(), 0.001);
	}

	private double saldoTeoricoDelMes() throws Exception {
		String resp = mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token)
				.param("mes", YearMonth.now().toString()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(resp, "$.saldoTeorico")).doubleValue();
	}

	@Test
	void unPedidoSeRetiraUnaSolaVez() throws Exception {
		int id = crearPedido(5000, "EFECTIVO");
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(venta("EFECTIVO", id, 20000)))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(venta("EFECTIVO", id, 20000)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void laSeniaNoPuedeSuperarLaVenta() throws Exception {
		int id = crearPedido(5000, "EFECTIVO");
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(venta("EFECTIVO", id, 3000)))
				.andExpect(status().isBadRequest());
	}

	/** El monto lo copia el servidor del pedido: lo que mande el navegador no cuenta. */
	@Test
	void laSeniaLaPoneElServidor() throws Exception {
		int id = crearPedido(5000, "EFECTIVO");
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(venta("EFECTIVO", id, 20000).replace("\"pedidoId\"", "\"senia\":19000,\"pedidoId\"")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.senia").value(5000.0));
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(venta("EFECTIVO", null, 1000).replace("\"items\"", "\"senia\":900,\"items\"")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.senia").doesNotExist());
	}

	// --- pedidos para elegir al vender -----------------------------------------------------

	@Test
	void listaLosPedidosConSeniaSinRetirar() throws Exception {
		int retirado = crearPedido(1000, "EFECTIVO");
		int pendiente = crearPedido(2000, "EFECTIVO");
		crearPedido(0, null);
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(venta("EFECTIVO", retirado, 20000)))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/pedidos/seniasSinRetirar").param("clienteId", "2")
				.header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + pendiente + ")].senia").value(2000.0))
				.andExpect(jsonPath("$[?(@.id == " + pendiente + ")].libros").value("Libro Señado"))
				.andExpect(jsonPath("$[?(@.id == " + retirado + ")]").isEmpty())
				.andExpect(jsonPath("$[?(@.senia == 0)]").isEmpty());

		// Los pedidos viejos no se ofrecen: hasta V28 nunca se vinculaban a la venta que los retiro.
		jdbcTemplate.update("UPDATE pe_pedido SET pe_fecha = ? WHERE pe_pedido_k = ?",
				java.time.LocalDateTime.now().minusDays(91), pendiente);
		mockMvc.perform(get("/pedidos/seniasSinRetirar").param("clienteId", "2")
				.header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + pendiente + ")]").isEmpty());

		mockMvc.perform(get("/pedidos/seniasSinRetirar").param("clienteId", "3")
				.header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + pendiente + ")]").isEmpty());
	}
}
