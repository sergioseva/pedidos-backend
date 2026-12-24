package com.librosmario.pedidos.controller;

import java.util.List;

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

	/** Factura de CONSIGNACION (la unica que vale para el resto de estos tests, salvo los de COMPRA). */
	private String factura(Integer cuentaProveedorId, String numero, double monto) {
		return "{\"tipo\":\"CONSIGNACION\",\"cuentaProveedorId\":" + cuentaProveedorId + ",\"numero\":\"" + numero + "\","
				+ "\"fecha\":\"2025-12-01\",\"vencimiento\":\"2026-01-01\",\"monto\":" + monto + "}";
	}

	/** Misma cuenta de proveedor que para consignacion: el tipo no decide la cuenta, decide la factura. */
	private String facturaDeCompra(Integer cuentaProveedorId, String numero, double monto) {
		return "{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":" + cuentaProveedorId + ",\"numero\":\"" + numero + "\","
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

	/** 3 de 'El Principito' entregados al comercio 1 (ver data.sql) son de la cuenta 1. */
	private int liquidarVentaDeComercio(int vendidos) throws Exception {
		String respuesta = mockMvc.perform(post("/remitos/consignacion/liquidar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"registrarPago\":false,\"lineas\":[{"
						+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
						+ "\"cantidadVendida\":" + vendidos + ",\"cantidadDevuelta\":0}]}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int remitoVentaId = ((Number) JsonPath.read(respuesta, "$.remitoVentaId")).intValue();
		String remito = mockMvc.perform(get("/remitos/" + remitoVentaId)
				.header("Authorization", "Bearer " + token))
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(remito, "$.items[0].ri_remito_item_k")).intValue();
	}

	/**
	 * El reclamo real: lo que vendio un comercio en consignacion tiene que poder facturarse al
	 * distribuidor igual que una venta de mostrador, con un identificador de que se vendio en
	 * consignacion y por cual comercio.
	 */
	@Test
	void unaVentaDeComercioHeredaLaCuentaDeLaEntregaYApareceComoConsignacion() throws Exception {
		liquidarVentaDeComercio(2);

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].origen").value("CONSIGNACION"))
				.andExpect(jsonPath("$[0].comercio").value("Hotel Costa Azul"))
				.andExpect(jsonPath("$[0].libro").value("El Principito"))
				.andExpect(jsonPath("$[0].cantidad").value(2))
				.andExpect(jsonPath("$[0].margenPct").value(40.0))
				.andExpect(jsonPath("$[0].montoAFacturar").value(1200.0)); // 2000 * 0.60
	}

	@Test
	void pendientesSinFiltroMezclaMostradorYConsignacion() throws Exception {
		liquidarVentaDeComercio(1);

		mockMvc.perform(get("/facturas/pendientes").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.origen == 'CONSIGNACION')].libro").value("El Principito"))
				.andExpect(jsonPath("$[?(@.origen == 'VENTA')].libro").value("Martin Fierro (ed. Catapulta)"));
	}

	@Test
	void seAsignaUnaVentaDeComercioAUnaFactura() throws Exception {
		int remitoItemId = liquidarVentaDeComercio(3);

		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-CONSIG-1", 1800.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"origen\":\"CONSIGNACION\",\"itemId\":" + remitoItemId + "}]}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/pendientes")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.id == " + facturaId + ")].montoAsignado").value(1800.0));
	}

	@Test
	void noSeAsignaUnaVentaDeComercioDeOtraCuenta() throws Exception {
		int remitoItemId = liquidarVentaDeComercio(1);

		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(2, "F-CONSIG-2", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"origen\":\"CONSIGNACION\",\"itemId\":" + remitoItemId + "}]}"))
				.andExpect(status().isBadRequest());
	}

	/**
	 * El resumen por cuenta (el que arma el desplegable) tiene que coincidir con el detalle: sin
	 * esto, una cuenta con pendientes solo de consignacion mostraria 0 y quedaria invisible.
	 */
	@Test
	void elResumenPorCuentaIncluyeLoVendidoEnConsignacion() throws Exception {
		liquidarVentaDeComercio(2);

		mockMvc.perform(get("/cuentasproveedor/pendiente")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.distribuidora == 'Distribuidora test')].totalPendiente").value(2000.0))
				.andExpect(jsonPath("$[?(@.distribuidora == 'Distribuidora test')].montoPendiente").value(1200.0));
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + ",\"margenPct\":35.0}]}"))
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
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
				.content("{\"tipo\":\"CONSIGNACION\",\"numero\":\"F-EDIT-1\",\"fecha\":\"2025-12-01\","
						+ "\"vencimiento\":\"2026-01-01\",\"monto\":950.0}"))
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
				.content("{\"tipo\":\"COMPRA\",\"numero\":\"FC-EDIT-1-CORREGIDO\",\"monto\":1000.0}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.numero").value("FC-EDIT-1-CORREGIDO"))
				// La cuenta de proveedor no se toca al editar.
				.andExpect(jsonPath("$.tipo").value("COMPRA"))
				.andExpect(jsonPath("$.cuentaProveedor.id").value(1));
	}

	/** El pedido que dio origen a esto: poder corregir si una factura es de consignacion o de compra en firme. */
	@Test
	void modificaElTipoDeUnaFacturaNoPagadaSinLibrosAsignados() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-EDIT-TIPO-1", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"numero\":\"F-EDIT-TIPO-1\",\"monto\":600.0}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.tipo").value("COMPRA"));
	}

	/** Si ya tiene libros asignados, solo tiene sentido seguir siendo de consignacion. */
	@Test
	void noSePuedeCambiarAFaCompraUnaFacturaConLibrosYaAsignados() throws Exception {
		int itemId = venderDeCuentaProveedor(1, 1, 1000.0);
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-EDIT-TIPO-2", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId + "/asignar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"numero\":\"F-EDIT-TIPO-2\",\"monto\":600.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void modificarSinTipoEsRechazada() throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(factura(1, "F-EDIT-TIPO-3", 600.0)))
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) JsonPath.read(f, "$.id")).intValue();

		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"F-EDIT-TIPO-3\",\"monto\":600.0}"))
				.andExpect(status().isBadRequest());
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
				.content("{\"tipo\":\"CONSIGNACION\",\"numero\":\"F-EDIT-2\",\"monto\":1.0}"))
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
				.content("{\"tipo\":\"CONSIGNACION\",\"numero\":\"F-EDIT-3\",\"monto\":0.0}"))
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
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
	void creaUnaFacturaDeCompraYLaListaPorCuentaYPorDistribuidora() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(facturaDeCompra(1, "FC-0001", 5000.0)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.numero").value("FC-0001"))
				.andExpect(jsonPath("$.pagada").value(false));

		// Cuenta 1 es de la distribuidora 1: filtrar por cualquiera de los dos la trae, igual
		// que una de consignacion -- el tipo no cambia que cuenta/distribuidora la busca.
		mockMvc.perform(get("/facturas")
				.header("Authorization", "Bearer " + token).param("cuentaProveedorId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].numero").value("FC-0001"));
		mockMvc.perform(get("/facturas")
				.header("Authorization", "Bearer " + token).param("distribuidoraId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].numero").value("FC-0001"));
	}

	@Test
	void facturaDeCompraSinCuentaProveedorEsRechazada() throws Exception {
		mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"numero\":\"FC-0002\",\"monto\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void facturaDeCompraConCuentaProveedorInexistenteEsRechazada() throws Exception {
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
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
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"NC-0002\","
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
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"NC-0003\","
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
				.content("{\"items\":[{\"origen\":\"VENTA\",\"itemId\":" + itemId + "}]}"))
				.andExpect(status().isBadRequest());
	}

	private int crear(String json) throws Exception {
		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(f, "$.id")).intValue();
	}

	private int notaDeCredito(int cuentaProveedorId, String numero, double monto) throws Exception {
		return crear("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":" + cuentaProveedorId + ",\"numero\":\"" + numero
				+ "\",\"fecha\":\"2025-12-01\",\"monto\":" + monto + ",\"notaCredito\":true}");
	}

	/**
	 * El caso de Gabriel: el resumen por cuenta suma lo facturado sin pagar (menos las notas que
	 * todavia descuentan) y lo vendido sin facturar. Una nota aplicada a una factura ya pagada no
	 * vuelve a descontar.
	 */
	@Test
	void elResumenPorCuentaSumaFacturasSinPagarYLoQueFaltaFacturar() throws Exception {
		int pagada = crear(facturaDeCompra(1, "PAGADA", 1000.0));
		aplicar(notaDeCredito(1, "NC-PAGADA", 100.0), pagada);
		pagar(pagada, "2025-12-10");
		int pendiente = crear(facturaDeCompra(1, "POLI", 221200.0));
		notaDeCredito(1, "NC-SUELTA", 17485.0);
		venderDeCuentaProveedor(1, 1, 1000.0);

		resumenDeLaCuenta1(203715.0, 600.0, 204315.0);
		// Aplicada a una factura todavia pendiente, descuenta igual que suelta.
		aplicar(notaDeCredito(1, "NC-APLICADA", 15.0), pendiente);
		resumenDeLaCuenta1(203700.0, 600.0, 204300.0);
		// Las facturas de una cuenta no se mezclan con las de otra.
		mockMvc.perform(get("/cuentasproveedor/pendiente").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.id == 2)].facturasSinPagar").value(0.0));
	}

	private void aplicar(int notaId, int facturaId) throws Exception {
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk());
	}

	private void resumenDeLaCuenta1(double facturas, double pendiente, double total) throws Exception {
		mockMvc.perform(get("/cuentasproveedor/pendiente").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.id == 1)].facturasSinPagar").value(facturas))
				.andExpect(jsonPath("$[?(@.id == 1)].montoPendiente").value(pendiente))
				.andExpect(jsonPath("$[?(@.id == 1)].deudaTotal").value(total));
	}

	private void pagar(int facturaId, String fecha) throws Exception {
		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", fecha).param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());
	}

	/**
	 * Si las notas de credito cubren toda la factura no sale plata: se marca pagada sin medio,
	 * sin gasto de mercaderia, y ya no se le puede sacar una nota (quedaria plata pagada que no
	 * sale de ninguna cuenta).
	 */
	@Test
	void unaFacturaSaldadaConNotasSePagaSinMedio() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-SALDADA", 500.0));
		int notaId = notaDeCredito(1, "NC-SALDA", 500.0);
		int otraId = crear(facturaDeCompra(1, "FC-OTRA", 900.0));
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk());

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token).param("fechaPago", "2026-01-10"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/facturas/" + facturaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.pagada").value(true))
				.andExpect(jsonPath("$.medioPago").doesNotExist())
				.andExpect(jsonPath("$.montoAPagar").value(0.0));
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(delete("/facturas/" + notaId + "/aplicar").header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(otraId)))
				.andExpect(status().isBadRequest());
	}

	/** Desde la factura: la nota sale con su cuenta y su tipo, ya aplicada a ella. */
	@Test
	void crearUnaNotaDeCreditoDesdeLaFacturaLaDejaAplicada() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-ATAJO", 1000.0));

		mockMvc.perform(post("/facturas/" + facturaId + "/notacredito")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"NC-ATAJO\",\"fecha\":\"2026-01-05\",\"monto\":250.0}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.notaCredito").value(true))
				.andExpect(jsonPath("$.tipo").value("COMPRA"))
				.andExpect(jsonPath("$.cuentaProveedor.id").value(1))
				.andExpect(jsonPath("$.aplicadaAFacturaId").value(facturaId));

		mockMvc.perform(get("/facturas/" + facturaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.montoAPagar").value(750.0));
	}

	/**
	 * Si el monto supera lo que queda de la factura no se carga nada: ni siquiera la nota suelta.
	 * Corre fuera de la transaccion del test, que si no esconde el rollback del servicio.
	 */
	@Test
	@Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
	void unaNotaDesdeLaFacturaQueLaSuperaNoQuedaCargada() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-ATAJO-2", 1000.0));
		String antes = mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + token))
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(post("/facturas/" + facturaId + "/notacredito")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"numero\":\"NC-DE-MAS\",\"fecha\":\"2026-01-05\",\"monto\":1500.0}"))
				.andExpect(status().isBadRequest());

		String despues = mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + token))
				.andReturn().getResponse().getContentAsString();
		org.junit.jupiter.api.Assertions.assertEquals(
				((List<?>) JsonPath.read(antes, "$")).size(), ((List<?>) JsonPath.read(despues, "$")).size());
		org.junit.jupiter.api.Assertions.assertFalse(despues.contains("NC-DE-MAS"));
		// Sin la transaccion del test la factura quedo guardada de verdad: se borra a mano.
		mockMvc.perform(delete("/facturas/" + facturaId).header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());
	}

	/** Con algo por pagar, el medio sigue siendo obligatorio. */
	@Test
	void conSaldoAPagarElMedioSigueSiendoObligatorio() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-CON-SALDO", 500.0));
		int notaId = notaDeCredito(1, "NC-PARCIAL", 200.0);
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk());

		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token).param("fechaPago", "2026-01-10"))
				.andExpect(status().isBadRequest());
	}

	/**
	 * El reclamo: la nota de credito se descontaba del pago en efectivo, pero Caja restaba el
	 * monto completo de la factura. Aplicada a la factura, esta pasa a pagar la diferencia.
	 */
	@Test
	void aplicarUnaNotaDeCreditoBajaLoQueSePagaDeLaFactura() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-NC-1", 1000.0));
		int notaId = notaDeCredito(1, "NC-1", 300.0);

		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.aplicada").value(true))
				.andExpect(jsonPath("$.aplicadaAFacturaId").value(facturaId))
				.andExpect(jsonPath("$.aplicadaAFacturaNumero").value("FC-NC-1"))
				.andExpect(jsonPath("$.aplicadaAFacturaPagada").value(false));

		mockMvc.perform(get("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.descuentoNotasCredito").value(300.0))
				.andExpect(jsonPath("$.montoAPagar").value(700.0));

		// Y al pagarla, el gasto de mercaderia es por lo que de verdad salio.
		pagar(facturaId, "2026-01-10");
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].monto").value(700.0));
	}

	/** Las notas cargadas antes, con el tilde suelto: se aplican despues a la factura ya pagada. */
	@Test
	void aplicarUnaNotaAUnaFacturaYaPagadaCorrigeSuGasto() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-NC-2", 1000.0));
		pagar(facturaId, "2026-01-10");
		int notaId = notaDeCredito(1, "NC-2", 250.0);

		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.aplicadaAFacturaPagada").value(true));
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(jsonPath("$[0].monto").value(750.0));

		// Quitarla devuelve el gasto al monto completo.
		mockMvc.perform(delete("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.aplicada").value(false))
				.andExpect(jsonPath("$.aplicadaAFacturaId").doesNotExist());
		mockMvc.perform(get("/gastos")
				.header("Authorization", "Bearer " + token).param("categoria", "MERCADERIA"))
				.andExpect(jsonPath("$[0].monto").value(1000.0));
	}

	@Test
	void pasarUnaNotaAOtraFacturaDevuelveElMontoALaPrimera() throws Exception {
		int primera = crear(facturaDeCompra(1, "FC-NC-3", 1000.0));
		int segunda = crear(facturaDeCompra(1, "FC-NC-4", 800.0));
		int notaId = notaDeCredito(1, "NC-3", 100.0);
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(primera)));
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(segunda)))
				.andExpect(status().isOk());

		mockMvc.perform(get("/facturas/" + primera).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.montoAPagar").value(1000.0));
		mockMvc.perform(get("/facturas/" + segunda).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.montoAPagar").value(700.0));
	}

	@Test
	void lasNotasNoPuedenSuperarElMontoDeLaFactura() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-NC-5", 500.0));
		int primera = notaDeCredito(1, "NC-5", 300.0);
		int segunda = notaDeCredito(1, "NC-6", 300.0);
		mockMvc.perform(post("/facturas/" + primera + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isOk());
		mockMvc.perform(post("/facturas/" + segunda + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unaNotaSoloSeAplicaAUnaFacturaDeLaMismaCuenta() throws Exception {
		int facturaId = crear(facturaDeCompra(2, "FC-NC-6", 1000.0));
		int notaId = notaDeCredito(1, "NC-7", 100.0);
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isBadRequest());
	}

	@Test
	void unaFacturaComunNoSeAplicaYUnaNotaNoSeAplicaAOtraNota() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-NC-7", 1000.0));
		int notaId = notaDeCredito(1, "NC-8", 100.0);
		int otraNota = notaDeCredito(1, "NC-9", 100.0);
		mockMvc.perform(post("/facturas/" + facturaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(otraNota)))
				.andExpect(status().isBadRequest());
	}

	/** Bajarle el monto a una factura no puede dejarla por debajo de sus notas: pagaria negativo. */
	@Test
	void elMontoDeUnaFacturaNoBajaDeSusNotasDeCredito() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-NC-8", 1000.0));
		int notaId = notaDeCredito(1, "NC-10", 400.0);
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)));
		mockMvc.perform(put("/facturas/" + facturaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"numero\":\"FC-NC-8\",\"monto\":300.0}"))
				.andExpect(status().isBadRequest());
		// Ni cambiarle el monto a la nota mientras esta aplicada.
		mockMvc.perform(put("/facturas/" + notaId)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"numero\":\"NC-10\",\"monto\":500.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void noSeBorraUnaNotaYaDescontadaDeUnPago() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-NC-9", 1000.0));
		int notaId = notaDeCredito(1, "NC-11", 100.0);
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)));
		pagar(facturaId, "2026-01-10");
		mockMvc.perform(delete("/facturas/" + notaId).header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest());
	}

	/** Borrar la factura pendiente deja libres sus notas, para aplicarlas a otra. */
	@Test
	void borrarUnaFacturaPendienteLiberaSusNotas() throws Exception {
		int facturaId = crear(facturaDeCompra(1, "FC-NC-10", 1000.0));
		int notaId = notaDeCredito(1, "NC-12", 100.0);
		mockMvc.perform(post("/facturas/" + notaId + "/aplicar")
				.header("Authorization", "Bearer " + token).param("facturaId", String.valueOf(facturaId)));
		mockMvc.perform(delete("/facturas/" + facturaId).header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/facturas/" + notaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.aplicada").value(false))
				.andExpect(jsonPath("$.aplicadaAFacturaId").doesNotExist());
	}

	/** aplicada ya no es un tilde suelto: al crear queda en false aunque venga en true. */
	@Test
	void unaNotaNuevaNoNaceAplicada() throws Exception {
		int notaId = crear("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"NC-13\","
				+ "\"monto\":100.0,\"notaCredito\":true,\"aplicada\":true}");
		mockMvc.perform(get("/facturas/" + notaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.aplicada").value(false));
	}

	// --- Facturas "huerfanas" (cuentaProveedor nulo, del modelo viejo) ---

	/**
	 * El bug real que motivo este test: una factura de COMPRA cargada antes de la unificacion de
	 * destinatario (con el modelo viejo, por distribuidoraId) quedo con cuentaProveedor nulo, y
	 * {@code buscar()} la excluia de CUALQUIER busqueda -- incluso sin filtros -- porque navegar
	 * "f.cuentaProveedor.distribuidora.id" genera un INNER JOIN implicito sin importar el
	 * "OR ... IS NULL" de al lado. En produccion esto hizo "desaparecer" una nota de credito real
	 * (ver data.sql, factura id=2, "NC-HUERFANA").
	 */
	@Test
	void unaFacturaHuerfanaSinCuentaProveedorApareceSinFiltros() throws Exception {
		mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.numero == 'NC-HUERFANA')]").isNotEmpty());
	}

	@Test
	void unaFacturaHuerfanaSinCuentaProveedorSeConsultaPorId() throws Exception {
		mockMvc.perform(get("/facturas/2").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.numero").value("NC-HUERFANA"))
				.andExpect(jsonPath("$.cuentaProveedor").doesNotExist());
	}

	@Test
	void requiresAuthentication() throws Exception {
		mockMvc.perform(get("/facturas")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/facturas/pendientes")).andExpect(status().isUnauthorized());
	}

	// --- Rol contable ------------------------------------------------------------------------

	/**
	 * A diferencia de Caja/Gastos/Socios/CierreCaja, Facturas no esta restringido a admin o
	 * contable: cargar una factura y asignarle lo pendiente es parte del trabajo normal de
	 * cualquier usuario autenticado (reclamo real: un vendedor sin ningun rol especial tiene que
	 * poder seguir usando esta pantalla).
	 */
	@Test
	void unVendedorSiPuedeVerFacturas() throws Exception {
		mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().isOk());
	}

	@Test
	void unContadorSiPuedeVerFacturas() throws Exception {
		mockMvc.perform(get("/facturas").header("Authorization", "Bearer " + contadorToken))
				.andExpect(status().isOk());
	}
}
