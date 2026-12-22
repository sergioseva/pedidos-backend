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

	// --- libros del pedido y pago dividido ------------------------------------------------

	private int crearPedidoConPrecio(double precio, double senia) throws Exception {
		String resp = mockMvc.perform(post("/pedidos")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cliente\":{\"id\":2},\"adomicilio\":false,\"total\":" + precio + ",\"senia\":" + senia
						+ ",\"medioPago\":\"TRANSFERENCIA_MERCADOPAGO\",\"pedidoItems\":[{\"libro\":\"Calma Color\","
						+ "\"isbn\":\"9789504976905\",\"cantidad\":1,\"precio\":" + precio + ",\"autor\":\"Disney\","
						+ "\"pedidoAeditorial\":{\"id\":1}}]}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(resp, "$.id");
	}

	/** La venta que retira el pedido carga sus libros sola: los necesita con su precio. */
	@Test
	void losPedidosSeniadosTraenSusLibrosConPrecio() throws Exception {
		int id = crearPedidoConPrecio(27900, 14000);

		mockMvc.perform(get("/pedidos/seniasSinRetirar").param("clienteId", "2")
				.header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == " + id + ")].items[0].isbn").value("9789504976905"))
				.andExpect(jsonPath("$[?(@.id == " + id + ")].items[0].libro").value("Calma Color"))
				.andExpect(jsonPath("$[?(@.id == " + id + ")].items[0].cantidad").value(1))
				.andExpect(jsonPath("$[?(@.id == " + id + ")].items[0].precio").value(27900.0));
	}

	private String ventaDividida(Integer pedidoId, double precio, String medio, String segundo, Double monto) {
		return ventaDividida(pedidoId, precio, precio, medio, segundo, monto);
	}

	/** El principal paga lo que falta para llegar a cobrado. */
	private String ventaDividida(Integer pedidoId, double precio, double cobrado, String medio, String segundo,
			Double monto) {
		String pedido = pedidoId == null ? "" : "\"pedidoId\":" + pedidoId + ",";
		String otros = segundo == null ? "" : otroPago(segundo, monto);
		return ventaConOtrosPagos(pedido, precio, medio, cobrado - (monto == null ? 0 : monto), otros);
	}

	private String otroPago(String medio, Double monto) {
		return "{\"medioPago\":\"" + medio + "\",\"monto\":" + monto + "}";
	}

	private String ventaConOtrosPagos(String pedido, double precio, String medio, Double principal, String otros) {
		return "{\"medioPago\":\"" + medio + "\"," + pedido + "\"montoPrincipal\":" + principal + ",\"otrosPagos\":[" + otros + "],"
				+ "\"items\":[{\"isbn\":\"1\","
				+ "\"libro\":\"Libro\",\"cantidad\":1,\"precio\":" + precio + "}]}";
	}

	/**
	 * El caso real: libro de 27900 con seña de 14000 por Mercado Pago; al retirarlo paga los
	 * 13900 que faltan, 10000 en efectivo y 3900 con tarjeta. Cada parte cae en su medio.
	 */
	@Test
	void unaVentaConPagoDivididoSumaCadaParteEnSuMedio() throws Exception {
		int id = crearPedidoConPrecio(27900, 14000);
		String resp = mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaDividida(id, 27900, 13900, "EFECTIVO", "TARJETA_DEBITO", 3900.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.senia").value(14000.0))
				.andExpect(jsonPath("$.otrosPagos[0].medioPago").value("TARJETA_DEBITO"))
				.andExpect(jsonPath("$.otrosPagos[0].monto").value(3900.0))
				.andReturn().getResponse().getContentAsString();
		int ventaId = JsonPath.read(resp, "$.id");

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].ventas").value(10000.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TARJETA_DEBITO')].ventas").value(3900.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].senias").value(14000.0))
				.andExpect(jsonPath("$[?(@.medioPago == 'TRANSFERENCIA_MERCADOPAGO')].ventas").value(0.0));

		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA' && @.origenId == " + ventaId + ")]", org.hamcrest.Matchers.hasSize(2)))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA' && @.medioPago == 'EFECTIVO')].monto").value(10000.0))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA' && @.medioPago == 'TARJETA_DEBITO')].monto").value(3900.0));

		// El historial que ve el vendedor tambien muestra las dos partes.
		mockMvc.perform(get("/ventas/search/findByAll")
				.header("Authorization", "Bearer " + vendedorToken))
				.andExpect(jsonPath("$[?(@.id == " + ventaId + ")].otrosPagos[0].medioPago").value("TARJETA_DEBITO"))
				.andExpect(jsonPath("$[?(@.id == " + ventaId + ")].otrosPagos[0].monto").value(3900.0));
	}

	// --- descuento en plata ------------------------------------------------------------------

	private String ventaConDescuento(double precio, String descuento) {
		return "{\"medioPago\":\"EFECTIVO\",\"descuento\":" + descuento + ",\"items\":[{\"isbn\":\"1\","
				+ "\"libro\":\"Libro\",\"cantidad\":1,\"precio\":" + precio + "}]}";
	}

	private double numero(String url, String param, String valor, String path) throws Exception {
		String resp = mockMvc.perform(get(url).header("Authorization", "Bearer " + token)
				.param(param, valor).param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andReturn().getResponse().getContentAsString();
		Object v;
		try {
			v = JsonPath.read(resp, path);
		} catch (com.jayway.jsonpath.PathNotFoundException e) {
			return 0d;
		}
		if (v instanceof java.util.List<?> l) {
			return l.isEmpty() ? 0d : ((Number) l.get(0)).doubleValue();
		}
		return ((Number) v).doubleValue();
	}

	/**
	 * Un libro de 1000 con 150 de descuento se vendio por 850: eso es el total, lo que entra a
	 * Caja por su medio, lo que suman los reportes y lo que cuenta el resultado del mes.
	 */
	@Test
	void unDescuentoEnPlataBajaElTotalYLoQueEntraACaja() throws Exception {
		String mes = hoy.substring(0, 7);
		double cajaAntes = numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'EFECTIVO')].ventas");
		double resultadoAntes = numero("/resultadomensual", "mes", mes, "$.ventasMostrador");
		double resumenAntes = numero("/ventas/estadisticas/resumen", "x", "", "$.total");
		double porDiaAntes = numero("/ventas/estadisticas/porDia", "x", "", "$[0].total");

		String resp = mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaConDescuento(1000, "150")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(850.0))
				.andExpect(jsonPath("$.descuento").value(150.0))
				.andReturn().getResponse().getContentAsString();
		int ventaId = JsonPath.read(resp, "$.id");

		org.junit.jupiter.api.Assertions.assertEquals(cajaAntes + 850,
				numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'EFECTIVO')].ventas"), 0.001);
		org.junit.jupiter.api.Assertions.assertEquals(resultadoAntes + 850,
				numero("/resultadomensual", "mes", mes, "$.ventasMostrador"), 0.001);
		org.junit.jupiter.api.Assertions.assertEquals(resumenAntes + 850,
				numero("/ventas/estadisticas/resumen", "x", "", "$.total"), 0.001);
		org.junit.jupiter.api.Assertions.assertEquals(porDiaAntes + 850,
				numero("/ventas/estadisticas/porDia", "x", "", "$[0].total"), 0.001);

		// El historial del vendedor muestra el descuento.
		mockMvc.perform(get("/ventas/search/findByAll")
				.header("Authorization", "Bearer " + vendedorToken))
				.andExpect(jsonPath("$[?(@.id == " + ventaId + ")].descuento").value(150.0))
				.andExpect(jsonPath("$[?(@.id == " + ventaId + ")].total").value(850.0));
	}

	@Test
	void elDescuentoNoPuedeSuperarLaVentaNiSerNegativo() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaConDescuento(1000, "1000.01")))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaConDescuento(1000, "-5")))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unDescuentoEnCeroNoQuedaCargado() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaConDescuento(1000, "0")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(1000.0))
				.andExpect(jsonPath("$.descuento").doesNotExist());
	}

	/** Con seña: el descuento baja el total y lo que queda por cobrar es el total menos la seña. */
	@Test
	void conSeniaElDescuentoBajaLoQueFaltaCobrar() throws Exception {
		int id = crearPedidoConPrecio(27900, 14000);
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"pedidoId\":" + id + ",\"descuento\":900,"
						+ "\"items\":[{\"isbn\":\"1\",\"libro\":\"Libro\",\"cantidad\":1,\"precio\":27900}]}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(27000.0))
				.andExpect(jsonPath("$.senia").value(14000.0));
	}

	@Test
	void elPagoDivididoNecesitaDosMediosDistintos() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaDividida(null, 1000, "EFECTIVO", "EFECTIVO", 300.0)))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaDividida(null, 1000, "EFECTIVO", "CHEQUE", 300.0)))
				.andExpect(status().isBadRequest());
	}

	/** La parte del segundo medio va de mas de cero a menos de lo que se cobra. */
	@Test
	void laParteDelSegundoMedioTieneQueSerMenorQueLoCobrado() throws Exception {
		for (Double monto : new Double[] { null, 0.0, 1000.0, 1500.0 }) {
			mockMvc.perform(post("/ventas")
					.header("Authorization", "Bearer " + vendedorToken)
					.contentType(MediaType.APPLICATION_JSON)
					.content(ventaDividida(null, 1000, "EFECTIVO", "TARJETA_CREDITO", monto)))
					.andExpect(status().isBadRequest());
		}
		// Con seña, lo cobrado es el resto: 600 de un ticket de 1000 con seña de 400.
		int id = crearPedidoConPrecio(1000, 400);
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaDividida(id, 1000, 600, "EFECTIVO", "TARJETA_CREDITO", 700.0)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void sinSegundoMedioElMontoSeDescarta() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(ventaDividida(null, 1000, "EFECTIVO", null, null)
						.replace("\"items\"", "\"montoSegundoMedio\":300,\"items\"")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.otrosPagos").isEmpty());

		mockMvc.perform(get("/caja/resumen")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.medioPago == 'EFECTIVO')].ventas").value(1000.0));
	}

	private org.springframework.test.web.servlet.ResultActions vender(String cuerpo) throws Exception {
		return mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + vendedorToken)
				.contentType(MediaType.APPLICATION_JSON)
				.content(cuerpo));
	}

	/** Efectivo, credito y debito en la misma venta: cada parte en su medio y el resto al principal. */
	@Test
	void unaVentaSePuedePagarConMasDeDosMedios() throws Exception {
		double efectivo = numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'EFECTIVO')].ventas");
		double credito = numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'TARJETA_CREDITO')].ventas");
		double debito = numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'TARJETA_DEBITO')].ventas");

		String resp = vender(ventaConOtrosPagos("", 10000, "EFECTIVO", 4499.5,
				otroPago("TARJETA_CREDITO", 3000.0) + "," + otroPago("TARJETA_DEBITO", 2500.5)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.total").value(10000.0))
				.andExpect(jsonPath("$.otrosPagos.length()").value(2))
				.andReturn().getResponse().getContentAsString();
		int ventaId = JsonPath.read(resp, "$.id");

		// Una venta normal en debito el mismo dia: lo suyo se suma a la parte de la otra.
		vender(venta("TARJETA_DEBITO", null, 1000)).andExpect(status().isCreated());

		org.junit.jupiter.api.Assertions.assertEquals(efectivo + 4499.5,
				numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'EFECTIVO')].ventas"), 0.001);
		org.junit.jupiter.api.Assertions.assertEquals(credito + 3000,
				numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'TARJETA_CREDITO')].ventas"), 0.001);
		org.junit.jupiter.api.Assertions.assertEquals(debito + 3500.5,
				numero("/caja/resumen", "x", "", "$[?(@.medioPago == 'TARJETA_DEBITO')].ventas"), 0.001);

		String fila = "$[?(@.origen == 'VENTA' && @.origenId == " + ventaId + " && @.medioPago == '";
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA' && @.origenId == " + ventaId + ")]",
						org.hamcrest.Matchers.hasSize(3)))
				.andExpect(jsonPath(fila + "EFECTIVO')].monto").value(4499.5))
				.andExpect(jsonPath(fila + "TARJETA_CREDITO')].monto").value(3000.0))
				.andExpect(jsonPath(fila + "TARJETA_DEBITO')].monto").value(2500.5));
	}

	/** Cada parte sola entra, pero juntas llegan a todo lo cobrado; y ningun medio se repite. */
	@Test
	void losOtrosMediosNoSeRepitenNiSumanTodoLoCobrado() throws Exception {
		vender(ventaConOtrosPagos("", 1000, "EFECTIVO", 0.0,
				otroPago("TARJETA_CREDITO", 600.0) + "," + otroPago("TARJETA_DEBITO", 400.0)))
				.andExpect(status().isBadRequest());
		vender(ventaConOtrosPagos("", 1000, "EFECTIVO", 500.0,
				otroPago("TARJETA_CREDITO", 200.0) + "," + otroPago("TARJETA_CREDITO", 300.0)))
				.andExpect(status().isBadRequest());
	}

	/**
	 * Caso real: a cobrar 85800 (125800 con seña de 40000), 20000 con tarjeta y nada mas. Se
	 * registraba igual, con los 65800 que faltaban anotados en efectivo.
	 */
	@Test
	void losMediosTienenQueSumarExactamenteLoQueSeCobra() throws Exception {
		int id = crearPedidoConPrecio(125800, 40000);
		String pedido = "\"pedidoId\":" + id + ",";
		String tarjeta = otroPago("TARJETA_CREDITO", 20000.0);
		for (Double efectivo : new Double[] { null, 0.0, 65799.99, 65800.01, 105800.0 }) {
			vender(ventaConOtrosPagos(pedido, 125800, "EFECTIVO", efectivo, tarjeta))
					.andExpect(status().isBadRequest());
		}
		vender(ventaConOtrosPagos(pedido, 125800, "EFECTIVO", 65800.0, tarjeta))
				.andExpect(status().isCreated());
	}

	/** Una pestaña abierta desde antes de actualizar manda el formato viejo: no se pierde la parte. */
	@Test
	void elFormatoAnteriorDePagoDivididoSigueEntrando() throws Exception {
		vender(venta("EFECTIVO", null, 1000).replace("\"items\"",
				"\"segundoMedioPago\":\"TARJETA_DEBITO\",\"montoSegundoMedio\":300,\"items\""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.otrosPagos[0].medioPago").value("TARJETA_DEBITO"))
				.andExpect(jsonPath("$.otrosPagos[0].monto").value(300.0))
				.andExpect(jsonPath("$.segundoMedioPago").doesNotExist());
	}

	@Test
	void borrarUnaVentaBorraSusPagos() throws Exception {
		String resp = vender(ventaDividida(null, 1000, "EFECTIVO", "TARJETA_DEBITO", 300.0))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		int ventaId = JsonPath.read(resp, "$.id");

		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/ventas/" + ventaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/caja/detalle")
				.header("Authorization", "Bearer " + token)
				.param("fechaDesde", hoy).param("fechaHasta", hoy))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA' && @.origenId == " + ventaId + ")]").isEmpty());
	}
}
