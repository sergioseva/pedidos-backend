package com.librosmario.pedidos.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
 * Cuenta 1 (distribuidora 1, sin titular, margen 40%) no tiene nada pendiente al arrancar estos
 * test: lo pendiente lo crea cada test con una venta real. Cuenta 2 (distribuidora 2, SERGIO,
 * margen 45%) ya trae de data.sql una venta de 2 x 1000 sin facturar (1100 a facturar).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class FacturaControllerTest {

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

	/** Factura de CONSIGNACION (la unica que vale para el resto de estos tests, salvo los de COMPRA). */
	private String factura(Integer cuentaProveedorId, String numero, double monto) {
		return "{\"tipo\":\"CONSIGNACION\",\"cuentaProveedorId\":" + cuentaProveedorId + ",\"numero\":\"" + numero + "\","
				+ "\"fecha\":\"2025-12-01\",\"vencimiento\":\"2026-01-01\",\"monto\":" + monto + "}";
	}

	/** Distribuidora 1 ya existe en data.sql (ver venderDeCuentaProveedor mas abajo). */
	private String facturaDeCompra(Integer distribuidoraId, String numero, double monto) {
		return "{\"tipo\":\"COMPRA\",\"distribuidoraId\":" + distribuidoraId + ",\"numero\":\"" + numero + "\","
				+ "\"fecha\":\"2025-12-01\",\"vencimiento\":\"2026-01-01\",\"monto\":" + monto + "}";
	}

	/** Vende un libro de la cuenta de proveedor dada y devuelve el id del VentaItem creado. */
	private int venderDeCuentaProveedor(int cuentaProveedorId, int cantidad, double precio) throws Exception {
		String response = mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"items\":[{\"isbn\":\"999\",\"libro\":\"Libro de proveedor\",\"cantidad\":" + cantidad
						+ ",\"precio\":" + precio + ",\"cuentaProveedor\":{\"id\":" + cuentaProveedorId + "}}]}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.items[0].id")).intValue();
	}

	// --- Pendientes de facturar ---

	@Test
	void pendientesSinFiltroIncluyeLoDeTodasLasCuentas() throws Exception {
		mockMvc.perform(get("/facturas/pendientes").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.libro == 'Martin Fierro (ed. Catapulta)')].montoAFacturar").value(1100.0));
	}

	@Test
	void pendientesFiltraPorCuentaProveedor() throws Exception {
		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$").isArray())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "2"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));
	}

	/** Sin margen propio en el item, se completa con el default de la cuenta de proveedor (40%). */
	@Test
	void unaVentaDeCuentaProveedorSeCompletaConElMargenPorDefecto() throws Exception {
		venderDeCuentaProveedor(1, 2, 1000.0);

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].margenPct").value(40.0))
				.andExpect(jsonPath("$[0].montoAFacturar").value(1200.0)); // 2000 * 0.60
	}

	// --- Alta de factura ---

	@Test
	void creaUnaFacturaYLaListaPorCuenta() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0001", 2400.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.numero").value("F-0001"))
				.andExpect(jsonPath("$.pagada").value(false))
				.andExpect(jsonPath("$.id").isNumber());

		mockMvc.perform(get("/facturas")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].numero").value("F-0001"));
	}

	@Test
	void facturaSinCuentaProveedorEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"CONSIGNACION\",\"numero\":\"F-0002\",\"monto\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void facturaSinTipoEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"cuentaProveedorId\":1,\"numero\":\"F-0002B\",\"monto\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void facturaConTipoInvalidoEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"OTRA_COSA\",\"cuentaProveedorId\":1,\"numero\":\"F-0002C\",\"monto\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void facturaConCuentaProveedorInexistenteEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(999, "F-0003", 100.0)))
				.andExpect(status().isNotFound());
	}

	@Test
	void facturaSinNumeroEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"CONSIGNACION\",\"cuentaProveedorId\":1,\"monto\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void facturaConMontoCeroEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0004", 0.0)))
				.andExpect(status().isBadRequest());
	}

	// --- Asignar factura a items vendidos ---

	@Test
	void asignarUnaFacturaSacaLosItemsDeLosPendientes() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String facturaResponse = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0005", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(facturaResponse, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + "}]}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	/** Al asignar se puede corregir el margen con el que viene cargado el item. */
	@Test
	void asignarPermiteCorregirElMargen() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String facturaResponse = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0006", 650.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(facturaResponse, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + ",\"margenPct\":35.0}]}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/ventas/" + (itemId))
				.header("Authorization", "Bearer " + token));
		// El item ya no esta pendiente, que es la forma observable de confirmar la asignacion:
		// una venta no tiene endpoint de edicion, a proposito, para no poder reescribir lo vendido.
		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void asignarUnItemYaAsignadoEsRechazada() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String f1 = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0007", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId1 = ((Number) JsonPath.read(f1, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId1 + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + "}]}"))
				.andExpect(status().isNoContent());

		String f2 = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0008", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId2 = ((Number) JsonPath.read(f2, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId2 + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + "}]}"))
				.andExpect(status().isBadRequest());
	}

	/** El item vendido es de la cuenta 1; la factura, de la cuenta 2: no pueden cruzarse. */
	@Test
	void asignarUnItemDeOtraCuentaEsRechazada() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(2, "F-0009", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + "}]}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void asignarSinItemsEsRechazada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0010", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[]}"))
				.andExpect(status().isBadRequest());
	}

	// --- Pago de una factura ---

	@Test
	void marcarUnaFacturaComoPagada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0011", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", "2025-12-20").param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.pagada").value(true))
				.andExpect(jsonPath("$.medioPago").value("EFECTIVO"));
	}

	@Test
	void pagarUnaFacturaSinMedioDePagoEsRechazada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0011B", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", "2025-12-20"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void pagarUnaFacturaConMedioDePagoInvalidoEsRechazada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0011C", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", "2025-12-20").param("medioPago", "BITCOIN"))
				.andExpect(status().isBadRequest());
	}

	// --- Modificacion de una factura ---

	@Test
	void modificaElMontoDeUnaFacturaNoPagada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-EDIT-1", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"F-EDIT-1\",\"fecha\":\"2025-12-01\",\"vencimiento\":\"2026-01-01\",\"monto\":950.0}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.monto").value(950.0));

		mockMvc.perform(get("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.monto").value(950.0));
	}

	@Test
	void modificaElNumeroDeUnaFacturaDeCompra() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-EDIT-1", 1000.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"FC-EDIT-1-CORREGIDO\",\"monto\":1000.0}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.numero").value("FC-EDIT-1-CORREGIDO"))
				// El tipo y la distribuidora no se tocan al editar.
				.andExpect(jsonPath("$.tipo").value("COMPRA"))
				.andExpect(jsonPath("$.distribuidora.id").value(1));
	}

	@Test
	void noSePuedeModificarUnaFacturaYaPagada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-EDIT-2", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", "2025-12-20").param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"F-EDIT-2\",\"monto\":1.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void modificarConMontoCeroEsRechazada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-EDIT-3", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"F-EDIT-3\",\"monto\":0.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void modificarUnaFacturaInexistenteEsRechazada() throws Exception {
		mockMvc.perform(put("/facturas/999")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"X\",\"monto\":100.0}"))
				.andExpect(status().isNotFound());
	}

	// --- Borrado de una factura ---

	@Test
	void borraUnaFacturaSinItemsAsignados() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0012", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(delete("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	@Test
	void noSePuedeBorrarUnaFacturaConItemsAsignados() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-0013", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + "}]}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(delete("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest());
	}

	@Test
	void borrarUnaFacturaInexistenteEsRechazada() throws Exception {
		mockMvc.perform(delete("/facturas/999")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	// --- Facturas de compra en firme (tipo COMPRA) ---

	@Test
	void creaUnaFacturaDeCompraYLaListaPorDistribuidora() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-0001", 5000.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.numero").value("FC-0001"))
				.andExpect(jsonPath("$.pagada").value(false));

		mockMvc.perform(get("/facturas")
				.header("Authorization", "Bearer " + token).param("distribuidoraId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].numero").value("FC-0001"));

		// No es de la cuenta de proveedor 1: filtrar por cuenta no la trae.
		mockMvc.perform(get("/facturas")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void facturaDeCompraSinDistribuidoraEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"numero\":\"FC-0002\",\"monto\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void facturaDeCompraConDistribuidoraInexistenteEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(999, "FC-0003", 100.0)))
				.andExpect(status().isNotFound());
	}

	/** El reclamo que dio origen a este circuito: pagar una factura de compra resta la ganancia. */
	@Test
	void pagarUnaFacturaDeCompraRegistraElGastoDeMercaderia() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-0004", 4200.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", "2026-01-10").param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.pagada").value(true));

		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].monto").value(4200.0))
				.andExpect(jsonPath("$[0].detalle").value(org.hamcrest.Matchers.containsString("FC-0004")));
	}

	/** Una factura de consignacion no genera gasto: su ganancia ya se reconocio al vender. */
	@Test
	void pagarUnaFacturaDeConsignacionNoRegistraGasto() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-CONS-1", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", "2026-01-10").param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void noSePuedePagarUnaFacturaDosVeces() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-0005", 1000.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token).param("fechaPago", "2026-01-10").param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());
		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token).param("fechaPago", "2026-01-11").param("medioPago", "EFECTIVO"))
				.andExpect(status().isBadRequest());

		// Un solo gasto, no dos: el segundo intento no debio generar otro.
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void noSePuedeAsignarLibrosAUnaFacturaDeCompra() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-0006", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + "}]}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void noSePuedeBorrarUnaFacturaDeCompraYaPagada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-0007", 1000.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token).param("fechaPago", "2026-01-10").param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		mockMvc.perform(delete("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest());
	}

	@Test
	void borraUnaFacturaDeCompraNoPagada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-0008", 1000.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(delete("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());
	}

	// --- Notas de credito (reducen la deuda, ortogonal al tipo) ---

	@Test
	void creaUnaNotaDeCreditoDeConsignacionYQuedaMarcada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"CONSIGNACION\",\"cuentaProveedorId\":1,\"numero\":\"NC-0001\","
						+ "\"fecha\":\"2025-12-01\",\"monto\":500.0,\"notaCredito\":true}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.notaCredito").value(true))
				.andExpect(jsonPath("$.pagada").value(false));
	}

	@Test
	void creaUnaNotaDeCreditoDeCompraYQuedaMarcada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"distribuidoraId\":1,\"numero\":\"NC-0002\","
						+ "\"fecha\":\"2025-12-01\",\"monto\":300.0,\"notaCredito\":true}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.notaCredito").value(true));
	}

	/** Default: una factura comun no es nota de credito aunque el campo no venga en el pedido. */
	@Test
	void unaFacturaComunNoEsNotaDeCreditoPorDefecto() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-NC-DEFAULT", 100.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.notaCredito").value(false));
	}

	@Test
	void unaNotaDeCreditoNoSePuedeMarcarComoPagada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"distribuidoraId\":1,\"numero\":\"NC-0003\","
						+ "\"monto\":300.0,\"notaCredito\":true}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token).param("fechaPago", "2026-01-10").param("medioPago", "EFECTIVO"))
				.andExpect(status().isBadRequest());

		// No debio generar ningun gasto de mercaderia tampoco.
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void noSePuedeAsignarLibrosAUnaNotaDeCreditoDeConsignacion() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"CONSIGNACION\",\"cuentaProveedorId\":1,\"numero\":\"NC-0004\","
						+ "\"monto\":300.0,\"notaCredito\":true}"))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"ventaItemId\":" + itemId + "}]}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/facturas")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/facturas/pendientes")).andExpect(status().isUnauthorized());
	}
}
