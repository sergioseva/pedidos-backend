package com.librosmario.pedidos.controller;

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
 * El comercio 1 tiene 5 'El Principito' a 1000 (dos entregas de 3 y 2) y comision del 20%.
 * El comercio 2 tiene 4 'Rayuela' a 3000 y no tiene comision cargada.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class LiquidacionConsignacionTest {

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

	private String linea(int vendidos, int devueltos) {
		return "{\"comercioId\":1,\"registrarPago\":false,\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\","
				+ "\"autor\":\"Saint-Exupery\",\"editorial\":\"Salamandra\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":" + vendidos + ",\"cantidadDevuelta\":" + devueltos + "}]}";
	}

	private org.springframework.test.web.servlet.ResultActions liquidar(String body) throws Exception {
		return mockMvc.perform(post("/remitos/consignacion/liquidar")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	@Test
	void liquidarVendidosEmiteRemitoDeVentaConComisionCongelada() throws Exception {
		liquidar(linea(3, 0))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.remitoVentaId").isNumber())
				.andExpect(jsonPath("$.remitoRetiroId").doesNotExist())
				.andExpect(jsonPath("$.totalTapa").value(3000.0))
				.andExpect(jsonPath("$.comision").value(20.0))
				.andExpect(jsonPath("$.netoAPagar").value(2400.0));
	}

	@Test
	void liquidarDevueltosEmiteSoloRemitoDeRetiro() throws Exception {
		liquidar(linea(0, 2))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.remitoRetiroId").isNumber())
				.andExpect(jsonPath("$.remitoVentaId").doesNotExist())
				.andExpect(jsonPath("$.netoAPagar").value(0.0));
	}

	@Test
	void liquidarMixtoEmiteLosDosRemitos() throws Exception {
		liquidar(linea(3, 2))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.remitoRetiroId").isNumber())
				.andExpect(jsonPath("$.remitoVentaId").isNumber())
				.andExpect(jsonPath("$.netoAPagar").value(2400.0));
	}

	/** Sin comision cargada el comercio paga el precio de tapa entero. */
	@Test
	void comercioSinComisionPagaTapaCompleta() throws Exception {
		liquidar("{\"comercioId\":2,\"registrarPago\":false,\"lineas\":[{"
				+ "\"isbn\":\"978-5555555555\",\"nombreLibro\":\"Rayuela\",\"precio\":3000.0,"
				+ "\"cantidadVendida\":2,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.totalTapa").value(6000.0))
				.andExpect(jsonPath("$.netoAPagar").value(6000.0));
	}

	@Test
	void registrarPagoEmiteElRecibo() throws Exception {
		liquidar("{\"comercioId\":1,\"registrarPago\":true,\"medioPago\":\"EFECTIVO\",\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":5,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.reciboId").isNumber())
				.andExpect(jsonPath("$.netoAPagar").value(4000.0));
	}

	private String vendidosConDescuento(int vendidos, String descuento, String pago) {
		return "{\"comercioId\":1," + pago + "\"descuento\":" + descuento + ",\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":" + vendidos + ",\"cantidadDevuelta\":0}]}";
	}

	/** El descuento en plata se resta del neto ya descontada la comision, y queda en el remito. */
	@Test
	void unDescuentoEnPlataSeRestaDelNeto() throws Exception {
		String respuesta = liquidar(vendidosConDescuento(3, "400", "\"registrarPago\":false,"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.totalTapa").value(3000.0))
				.andExpect(jsonPath("$.descuento").value(400.0))
				.andExpect(jsonPath("$.netoAPagar").value(2000.0))
				.andReturn().getResponse().getContentAsString();
		int remitoId = com.jayway.jsonpath.JsonPath.read(respuesta, "$.remitoVentaId");

		mockMvc.perform(get("/remitos/" + remitoId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.re_descuento").value(400.0))
				.andExpect(jsonPath("$.saldo").value(2000.0))
				.andExpect(jsonPath("$.pagado").value(false));
	}

	/** Pagando todo en el acto, el recibo sale por el neto con el descuento: el remito queda pago. */
	@Test
	void conDescuentoElPagoCompletoEsElNetoDescontado() throws Exception {
		String respuesta = liquidar(vendidosConDescuento(3, "400",
				"\"registrarPago\":true,\"medioPago\":\"EFECTIVO\","))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.reciboId").isNumber())
				.andReturn().getResponse().getContentAsString();
		int remitoId = com.jayway.jsonpath.JsonPath.read(respuesta, "$.remitoVentaId");

		mockMvc.perform(get("/remitos/" + remitoId)
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.cobrado").value(2000.0))
				.andExpect(jsonPath("$.pagado").value(true));
	}

	@Test
	void elDescuentoNoPuedeSuperarElNeto() throws Exception {
		liquidar(vendidosConDescuento(3, "2400.01", "\"registrarPago\":false,"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void elDescuentoNoPuedeSerNegativo() throws Exception {
		liquidar(vendidosConDescuento(3, "-10", "\"registrarPago\":false,"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void sinVendidosNoHayDescuento() throws Exception {
		liquidar("{\"comercioId\":1,\"registrarPago\":false,\"descuento\":100,\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":0,\"cantidadDevuelta\":2}]}")
				.andExpect(status().isBadRequest());
	}

	/** Consulta de Ventas muestra el neto que de verdad paga el comercio, descuento incluido. */
	@Test
	void consultaDeVentasMuestraElNetoConDescuento() throws Exception {
		String respuesta = liquidar(vendidosConDescuento(3, "400", "\"registrarPago\":false,"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int remitoId = com.jayway.jsonpath.JsonPath.read(respuesta, "$.remitoVentaId");

		mockMvc.perform(get("/ventas/consignacion")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.remitoId == " + remitoId + ")].descuento").value(400.0))
				.andExpect(jsonPath("$[?(@.remitoId == " + remitoId + ")].neto").value(2000.0));
	}

	@Test
	void sinRegistrarPagoNoHayRecibo() throws Exception {
		liquidar(linea(3, 0))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.reciboId").doesNotExist());
	}

	/**
	 * Cada remito lleva SOLO su lado de la liquidacion. Si el de retiro arrastrara los vendidos,
	 * el comercio firmaria la devolucion de libros que en realidad vendio.
	 */
	@Test
	void cadaRemitoLlevaSoloSusItems() throws Exception {
		// 3 vendidos de 'El Principito' y 2 devueltos de 'Rayuela' (comercio 1 tiene los dos).
		String respuesta = liquidar("{\"comercioId\":1,\"registrarPago\":false,\"lineas\":["
				+ "{\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":3,\"cantidadDevuelta\":0},"
				+ "{\"isbn\":\"978-7777777777\",\"nombreLibro\":\"Martin Fierro\",\"precio\":2000.0,"
				+ "\"cantidadVendida\":0,\"cantidadDevuelta\":2}]}")
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		String retiroId = respuesta.replaceAll(".*\"remitoRetiroId\":(\\d+).*", "$1");
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/" + retiroId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].ri_nombre_libro").value("Martin Fierro"))
				.andExpect(jsonPath("$.items[0].ri_cantidad").value(2));

		mockMvc.perform(get("/remitos/" + ventaId)
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].ri_nombre_libro").value("El Principito"))
				.andExpect(jsonPath("$.items[0].ri_cantidad").value(3));
	}

	/** Un titulo con vendidos Y devueltos aparece en los dos remitos, con su cantidad propia. */
	@Test
	void unTituloPartidoVaALosDosRemitosConSuCantidad() throws Exception {
		String respuesta = liquidar(linea(3, 2))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		String retiroId = respuesta.replaceAll(".*\"remitoRetiroId\":(\\d+).*", "$1");
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/" + retiroId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].ri_cantidad").value(2));
		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].ri_cantidad").value(3));
	}

	/**
	 * El reclamo real: lo que la libreria consigna a un comercio puede a su vez ser de una cuenta
	 * de proveedor (data.sql: la entrega de 'El Principito' al comercio 1 es de la cuenta 1), y el
	 * remito de venta que genera la liquidacion tiene que heredarla -- para poder facturarla
	 * despues igual que una venta de mostrador.
	 */
	@Test
	void elRemitoDeVentaHeredaLaCuentaDeProveedorDeLaEntrega() throws Exception {
		String respuesta = liquidar(linea(2, 0))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.items[0].cuentaProveedor.id").value(1))
				.andExpect(jsonPath("$.items[0].margenPct").value(40.0));
	}

	/** 'Rayuela' (comercio 2) se entrego sin cuenta de proveedor: es stock propio. */
	@Test
	void unaVentaDeStockPropioNoHeredaNingunaCuenta() throws Exception {
		String respuesta = liquidar("{\"comercioId\":2,\"registrarPago\":false,\"lineas\":[{"
				+ "\"isbn\":\"978-5555555555\",\"nombreLibro\":\"Rayuela\",\"precio\":3000.0,"
				+ "\"cantidadVendida\":2,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.items[0].cuentaProveedor").doesNotExist());
	}

	// --- El saldo es lo que no se puede romper ---

	@Test
	void noSePuedeLiquidarMasDeLoQueTieneElComercio() throws Exception {
		liquidar(linea(6, 0))
				.andExpect(status().isBadRequest());
	}

	/** Vendidos y devueltos se suman: 3 + 3 sobre un saldo de 5 no entra. */
	@Test
	void vendidosYDevueltosSeSumanContraElSaldo() throws Exception {
		liquidar(linea(3, 3))
				.andExpect(status().isBadRequest());
	}

	/** Dos filas del mismo titulo tambien se suman entre si. */
	@Test
	void lineasRepetidasDelMismoTituloSeAgregan() throws Exception {
		liquidar("{\"comercioId\":1,\"registrarPago\":false,\"lineas\":["
				+ "{\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":3,\"cantidadDevuelta\":0},"
				+ "{\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":3,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isBadRequest());
	}

	/**
	 * Dos libros distintos con el mismo ISBN no comparten saldo. Con la clave armada solo con el
	 * ISBN, el saldo de 'El Principito' (5) y el de 'Zz Libro Clonado' (1) se sumaban y liquidar
	 * 6 del primero pasaba, dejando al otro en negativo.
	 */
	@Test
	void tituloDistintoConElMismoIsbnNoPrestaSuSaldo() throws Exception {
		liquidar(linea(6, 0))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token)
				.param("comercioId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.nombreLibro == 'Zz Libro Clonado')].cantidad").value(1));
	}

	@Test
	void noSePuedeLiquidarUnTituloQueElComercioNoTiene() throws Exception {
		liquidar("{\"comercioId\":1,\"registrarPago\":false,\"lineas\":[{"
				+ "\"isbn\":\"978-0000000000\",\"nombreLibro\":\"Libro Ajeno\",\"precio\":100.0,"
				+ "\"cantidadVendida\":1,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isBadRequest());
	}

	@Test
	void cantidadNegativaEsRechazada() throws Exception {
		liquidar(linea(-1, 0))
				.andExpect(status().isBadRequest());
	}

	@Test
	void liquidacionVaciaEsRechazada() throws Exception {
		liquidar(linea(0, 0))
				.andExpect(status().isBadRequest());
	}

	/** Una liquidacion invalida no debe dejar ningun documento a medio emitir. */
	@Test
	void liquidacionInvalidaNoEmiteNingunDocumento() throws Exception {
		liquidar("{\"comercioId\":1,\"registrarPago\":false,\"lineas\":["
				+ "{\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":0,\"cantidadDevuelta\":2},"
				+ "{\"isbn\":\"978-9999999999\",\"nombreLibro\":\"Inexistente\",\"precio\":100.0,"
				+ "\"cantidadVendida\":1,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isBadRequest());

		// El saldo quedo intacto: si el retiro se hubiera emitido, serian 3.
		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token)
				.param("comercioId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].cantidad").value(5));
	}

	// --- El estado de cuenta refleja los movimientos ---

	@Test
	void elEstadoDeCuentaDescuentaLoVendidoYLoDevuelto() throws Exception {
		liquidar(linea(1, 2)).andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token)
				.param("comercioId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].entregado").value(5))
				.andExpect(jsonPath("$[0].vendido").value(1))
				.andExpect(jsonPath("$[0].devuelto").value(2))
				.andExpect(jsonPath("$[0].cantidad").value(2))
				.andExpect(jsonPath("$[0].subtotal").value(2000.0));
	}

	/** Saldado por completo, el titulo desaparece; los demas del comercio siguen ahi. */
	@Test
	void elTituloSaldadoDesapareceDelEstadoDeCuenta() throws Exception {
		liquidar(linea(5, 0)).andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token)
				.param("comercioId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')]").isEmpty())
				.andExpect(jsonPath("$[?(@.nombreLibro == 'Martin Fierro')]").isNotEmpty());
	}

	/** Liquidar en dos tandas tiene que dar lo mismo que liquidar de una. */
	@Test
	void liquidacionesSucesivasAcumulan() throws Exception {
		liquidar(linea(2, 0)).andExpect(status().isCreated());
		liquidar(linea(2, 0)).andExpect(status().isCreated());
		liquidar(linea(2, 0)).andExpect(status().isBadRequest());

		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token)
				.param("comercioId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].cantidad").value(1));
	}

	// --- Precios actualizables ---

	private org.springframework.test.web.servlet.ResultActions actualizarPrecio(double precio) throws Exception {
		return mockMvc.perform(put("/remitos/consignacion/precio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"isbn\":\"978-1234567890\","
						+ "\"nombreLibro\":\"El Principito\",\"precio\":" + precio + "}"));
	}

	@Test
	void elSaldoSeValuaConElPrecioNuevo() throws Exception {
		actualizarPrecio(2000.0).andExpect(status().isNoContent());

		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token).param("comercioId", "1"))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].precio").value(2000.0))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].subtotal").value(10000.0));
	}

	/** El remito de entrega ya se firmo: tiene que seguir diciendo con que precio salio. */
	@Test
	void elRemitoDeEntregaConservaSuPrecio() throws Exception {
		actualizarPrecio(2000.0).andExpect(status().isNoContent());

		mockMvc.perform(get("/remitos/3").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.items[?(@.ri_nombre_libro == 'El Principito')].ri_precio")
						.value(1000.0));
	}

	@Test
	void seCobraElPrecioNuevoAlLiquidar() throws Exception {
		actualizarPrecio(2000.0).andExpect(status().isNoContent());

		liquidar("{\"comercioId\":1,\"registrarPago\":false,\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":2000.0,"
				+ "\"cantidadVendida\":2,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.totalTapa").value(4000.0))
				.andExpect(jsonPath("$.netoAPagar").value(3200.0));
	}

	@Test
	void unPrecioNegativoEsRechazado() throws Exception {
		actualizarPrecio(-5.0).andExpect(status().isBadRequest());
	}

	@Test
	void noSePuedeActualizarUnTituloQueElComercioNoTiene() throws Exception {
		mockMvc.perform(put("/remitos/consignacion/precio")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"isbn\":\"000\",\"nombreLibro\":\"Ajeno\",\"precio\":10}"))
				.andExpect(status().isNotFound());
	}

	// --- Cuenta de proveedor actualizable (libros consignados antes de que existiera esta cuenta) ---

	/**
	 * 'El Principito' del comercio 1 se entrego en dos remitos (data.sql): 3 ejemplares de la
	 * cuenta 1 (remito 3) y 2 de stock propio (remito 4, sin cuenta). La cuenta vigente a mostrar
	 * es la de la entrega mas reciente CON cuenta -- mismo criterio que usa la liquidacion.
	 */
	@Test
	void cuentasProveedorDeConsignacionTraeLaCuentaVigente() throws Exception {
		mockMvc.perform(get("/remitos/consignacion/1/cuentasproveedor")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].cuentaProveedorId").value(1))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].margenPct").value(40.0));
	}

	/** 'Martin Fierro' (remito 3, item 6) nunca tuvo cuenta: es stock propio y no debe listarse. */
	@Test
	void cuentasProveedorDeConsignacionNoIncluyeStockPropio() throws Exception {
		mockMvc.perform(get("/remitos/consignacion/1/cuentasproveedor")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.nombreLibro == 'Martin Fierro')]").isEmpty());
	}

	private org.springframework.test.web.servlet.ResultActions actualizarCuentaProveedor(Integer cuentaProveedorId) throws Exception {
		String cuenta = cuentaProveedorId == null ? "null" : cuentaProveedorId.toString();
		return mockMvc.perform(put("/remitos/consignacion/cuentaproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"isbn\":\"978-1234567890\","
						+ "\"nombreLibro\":\"El Principito\",\"cuentaProveedorId\":" + cuenta + "}"));
	}

	/** Corrige las DOS entregas del titulo a la vez, aunque una ya tuviera otra cuenta cargada. */
	@Test
	void actualizarCuentaProveedorAplicaATodasLasEntregasDelTitulo() throws Exception {
		actualizarCuentaProveedor(2).andExpect(status().isNoContent());

		mockMvc.perform(get("/remitos/consignacion/1/cuentasproveedor")
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].cuentaProveedorId").value(2))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].margenPct").value(45.0));
	}

	/** Lo que se liquida de ahi en mas tiene que heredar la cuenta corregida, no la vieja. */
	@Test
	void unaVentaPosteriorHeredaLaCuentaCorregida() throws Exception {
		actualizarCuentaProveedor(2).andExpect(status().isNoContent());

		String respuesta = liquidar(linea(2, 0))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.items[0].cuentaProveedor.id").value(2))
				.andExpect(jsonPath("$.items[0].margenPct").value(45.0));
	}

	@Test
	void actualizarCuentaProveedorPermiteElegirMargenPropio() throws Exception {
		mockMvc.perform(put("/remitos/consignacion/cuentaproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\","
						+ "\"cuentaProveedorId\":2,\"margenPct\":15.0}"))
				.andExpect(status().isNoContent());

		mockMvc.perform(get("/remitos/consignacion/1/cuentasproveedor")
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].margenPct").value(15.0));
	}

	/** null vuelve el titulo a stock propio: deja de listarse y de heredarse al vender. */
	@Test
	void actualizarCuentaProveedorANullVuelveAStockPropio() throws Exception {
		actualizarCuentaProveedor(null).andExpect(status().isNoContent());

		mockMvc.perform(get("/remitos/consignacion/1/cuentasproveedor")
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')]").isEmpty());
	}

	@Test
	void actualizarCuentaProveedorConCuentaInexistenteEsRechazada() throws Exception {
		actualizarCuentaProveedor(999).andExpect(status().isNotFound());
	}

	@Test
	void noSePuedeActualizarCuentaDeUnTituloQueElComercioNoTiene() throws Exception {
		mockMvc.perform(put("/remitos/consignacion/cuentaproveedor")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"comercioId\":1,\"isbn\":\"000\",\"nombreLibro\":\"Ajeno\",\"cuentaProveedorId\":1}"))
				.andExpect(status().isNotFound());
	}

	/**
	 * Solo se actualizan los titulos cuyo ISBN sigue coincidiendo con el catalogo; el resto queda
	 * para corregir a mano y por eso se informa cuantos son.
	 *
	 * Los dos que matchean son 'El Principito' y 'Zz Libro Clonado', que comparten ISBN: buscar
	 * por ISBN les asigna el mismo precio aunque sean libros distintos. Es el limite de este
	 * atajo, y la razon por la que la edicion manual tiene que seguir existiendo.
	 */
	@Test
	void traerPreciosDelCatalogoInformaLosQueNoCoinciden() throws Exception {
		mockMvc.perform(post("/remitos/consignacion/1/precios")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.actualizados").value(2))
				.andExpect(jsonPath("$.sinCoincidencia").value(2));

		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token).param("comercioId", "1"))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].precio").value(4000.0));
	}

	@Test
	void traerPreciosDelCatalogoNoTocaElRemitoDeEntrega() throws Exception {
		mockMvc.perform(post("/remitos/consignacion/1/precios")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk());

		mockMvc.perform(get("/remitos/3").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.items[?(@.ri_nombre_libro == 'El Principito')].ri_precio")
						.value(1000.0));
	}

	// --- Recibo diferido ---

	/** La consulta necesita distinguir lo cobrado de lo pendiente para poder ir a cobrarlo. */
	@Test
	void elRemitoDeVentaSabeSiEstaPagado() throws Exception {
		String respuesta = liquidar(linea(3, 0)).andReturn().getResponse().getContentAsString();
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.pagado").value(false))
				.andExpect(jsonPath("$.recibos").isEmpty());

		mockMvc.perform(post("/remitos/" + ventaId + "/recibo")
				.header("Authorization", "Bearer " + token).param("medioPago", "EFECTIVO"))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.pagado").value(true))
				.andExpect(jsonPath("$.recibos[0].rc_medio_pago").value("EFECTIVO"))
				.andExpect(jsonPath("$.recibos[0].rc_monto").value(2400.0))
				.andExpect(jsonPath("$.saldo").value(0.0));
	}

	/** Los remitos de entrega y retiro no son cobrables, asi que nunca figuran como impagos. */
	@Test
	void soloElRemitoDeVentaTieneEstadoDePago() throws Exception {
		liquidar(linea(0, 2)).andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/search/findByAny")
				.header("Authorization", "Bearer " + token)
				.param("parametro", "")
				.param("tipo", "RETIRO"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].recibos").isEmpty());
	}

	@Test
	void sePuedeEmitirElReciboMasTarde() throws Exception {
		String respuesta = liquidar(linea(5, 0))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String remitoVentaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(post("/remitos/" + remitoVentaId + "/recibo")
				.header("Authorization", "Bearer " + token)
				.param("medioPago", "TRANSFERENCIA_BBVA"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.rc_monto").value(4000.0))
				.andExpect(jsonPath("$.rc_medio_pago").value("TRANSFERENCIA_BBVA"));
	}

	@Test
	void noSePuedeEmitirDosVecesElMismoRecibo() throws Exception {
		String respuesta = liquidar(linea(5, 0)).andReturn().getResponse().getContentAsString();
		String remitoVentaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(post("/remitos/" + remitoVentaId + "/recibo")
				.header("Authorization", "Bearer " + token).param("medioPago", "EFECTIVO"))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/remitos/" + remitoVentaId + "/recibo")
				.header("Authorization", "Bearer " + token).param("medioPago", "EFECTIVO"))
				.andExpect(status().isBadRequest());
	}

	// --- Pagos parciales ---

	private String ventaSinPagar(int vendidos) throws Exception {
		String respuesta = liquidar(linea(vendidos, 0)).andReturn().getResponse().getContentAsString();
		return respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");
	}

	private org.springframework.test.web.servlet.ResultActions pagar(String remitoId, String monto)
			throws Exception {
		return mockMvc.perform(post("/remitos/" + remitoId + "/recibo")
				.header("Authorization", "Bearer " + token)
				.param("medioPago", "EFECTIVO").param("monto", monto));
	}

	/** El comercio deposita lo que puede: el remito queda con saldo y sigue debiendo. */
	@Test
	void unPagoParcialDejaSaldo() throws Exception {
		String ventaId = ventaSinPagar(5); // neto 4000

		pagar(ventaId, "1500").andExpect(status().isCreated())
				.andExpect(jsonPath("$.rc_monto").value(1500.0));

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.pagado").value(false))
				.andExpect(jsonPath("$.cobrado").value(1500.0))
				.andExpect(jsonPath("$.saldo").value(2500.0));
	}

	@Test
	void variosPagosParcialesCompletanElRemito() throws Exception {
		String ventaId = ventaSinPagar(5);

		pagar(ventaId, "1500").andExpect(status().isCreated());
		pagar(ventaId, "2500").andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.pagado").value(true))
				.andExpect(jsonPath("$.recibos.length()").value(2))
				.andExpect(jsonPath("$.saldo").value(0.0));

		pagar(ventaId, "1").andExpect(status().isBadRequest());
	}

	/** Sin monto se cobra lo que queda, no el total del remito otra vez. */
	@Test
	void pagarSinMontoCobraElSaldo() throws Exception {
		String ventaId = ventaSinPagar(5);
		pagar(ventaId, "1000").andExpect(status().isCreated());

		mockMvc.perform(post("/remitos/" + ventaId + "/recibo")
				.header("Authorization", "Bearer " + token).param("medioPago", "EFECTIVO"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.rc_monto").value(3000.0));
	}

	@Test
	void unPagoNoPuedePasarseDelSaldo() throws Exception {
		String ventaId = ventaSinPagar(5);
		pagar(ventaId, "3000").andExpect(status().isCreated());
		pagar(ventaId, "1000.01").andExpect(status().isBadRequest());
	}

	@Test
	void unPagoTieneQueSerMayorQueCero() throws Exception {
		String ventaId = ventaSinPagar(5);
		pagar(ventaId, "0").andExpect(status().isBadRequest());
		pagar(ventaId, "-100").andExpect(status().isBadRequest());
	}

	/** Una venta pagada en parte se sigue debiendo, asi que tiene que seguir apareciendo. */
	@Test
	void unaVentaPagadaEnParteSigueEntreLasImpagas() throws Exception {
		String ventaId = ventaSinPagar(5);
		pagar(ventaId, "1000").andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/consignacion/impagos").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.re_remito_k == " + ventaId + ")]").isNotEmpty());

		pagar(ventaId, "3000").andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/consignacion/impagos").header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.re_remito_k == " + ventaId + ")]").isEmpty());
	}

	@Test
	void liquidarConPagoParcial() throws Exception {
		String respuesta = liquidar("{\"comercioId\":1,\"registrarPago\":true,\"medioPago\":\"EFECTIVO\","
				+ "\"montoPago\":1000,\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":5,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.reciboId").isNumber())
				.andReturn().getResponse().getContentAsString();
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/" + ventaId).header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.cobrado").value(1000.0))
				.andExpect(jsonPath("$.saldo").value(3000.0));
	}

	/** Todo o nada: un pago que se pasa del neto no deja emitida la liquidacion sin su pago. */
	@Test
	void liquidarConPagoMayorAlNetoNoEmiteNada() throws Exception {
		liquidar("{\"comercioId\":1,\"registrarPago\":true,\"medioPago\":\"EFECTIVO\","
				+ "\"montoPago\":99999,\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":5,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/remitos/consignacion/estadocuenta")
				.header("Authorization", "Bearer " + token).param("comercioId", "1"))
				.andExpect(jsonPath("$[?(@.nombreLibro == 'El Principito')].cantidad").value(5));
	}

	/** Un remito de devolucion a distribuidora no es cobrable. */
	@Test
	void noSePuedeEmitirReciboDeUnRemitoQueNoEsDeVenta() throws Exception {
		mockMvc.perform(post("/remitos/1/recibo")
				.header("Authorization", "Bearer " + token).param("medioPago", "EFECTIVO"))
				.andExpect(status().isBadRequest());
	}

	/**
	 * La consulta de impagos no pide periodo: sin eso, una venta vieja sin cobrar quedaria
	 * invisible hasta ensanchar el rango de fechas a mano, que es justo el problema que resuelve.
	 */
	@Test
	void ventasSinPagarApareceLaVentaRecienLiquidada() throws Exception {
		liquidar(linea(3, 0)).andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/consignacion/impagos")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.items[0].ri_nombre_libro == 'El Principito')]").isNotEmpty());
	}

	@Test
	void ventasSinPagarNoIncluyeLasYaCobradas() throws Exception {
		String respuesta = liquidar("{\"comercioId\":1,\"registrarPago\":true,\"medioPago\":\"EFECTIVO\",\"lineas\":[{"
				+ "\"isbn\":\"978-1234567890\",\"nombreLibro\":\"El Principito\",\"precio\":1000.0,"
				+ "\"cantidadVendida\":3,\"cantidadDevuelta\":0}]}")
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String ventaId = respuesta.replaceAll(".*\"remitoVentaId\":(\\d+).*", "$1");

		mockMvc.perform(get("/remitos/consignacion/impagos")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.re_remito_k == " + ventaId + ")]").isEmpty());
	}

	/** Ni entregas ni retiros son cobrables: solo las ventas pueden aparecer como impagas. */
	@Test
	void ventasSinPagarSoloTraeRemitosDeVenta() throws Exception {
		// Deja un retiro Y una venta impaga, para probar que el retiro queda afuera.
		liquidar(linea(3, 2)).andExpect(status().isCreated());

		mockMvc.perform(get("/remitos/consignacion/impagos")
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].re_tipo").value("VENTA_CONSIGNACION"));
	}

	@Test
	void requiereAutenticacion() throws Exception {
		mockMvc.perform(post("/remitos/consignacion/liquidar")
				.contentType(MediaType.APPLICATION_JSON).content(linea(1, 0)))
				.andExpect(status().isUnauthorized());
	}
}
