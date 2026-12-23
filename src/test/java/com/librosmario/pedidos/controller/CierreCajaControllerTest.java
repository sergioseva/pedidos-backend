package com.librosmario.pedidos.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.librosmario.pedidos.security.JwtTokenProvider;

/**
 * Diciembre de 2025 tiene: una venta a la cuenta 'Zz Comercio Cierre Test' (comision 20%, neto
 * 2.400, cobrado el 13); una venta de mostrador de un libro de la cuenta de proveedor 'Zz
 * Distribuidora Cierre Test' por 4.000 (margen 40% -> 1.600 de ganancia para el resultado del
 * mes, pero el cliente paga el ticket completo en caja), con su factura de 2.400 ya pagada el 15
 * (esa es la salida de caja, no la venta); gastos por 1.120.600 (sueldos + servicios + fletes); y
 * un aporte de Gabriel de 297.850,65. Son entidades propias, para no alterar los conteos que ya
 * dan por ciertos ComercioControllerTest, CuentaProveedorControllerTest y RemitoControllerTest.
 *
 * No hay ninguna Venta de mostrador en ese mes fijo a proposito: /ventas/reporte y otras
 * consultas de Venta usan por defecto los ultimos 30 dias desde "ahora", asi que una fila fija en
 * una fecha pasada queda adentro o afuera de ese rango segun cuando corra la suite. La cobertura
 * de ventasMostrador se hace aparte, registrando una venta real y pidiendo el mes actual.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class CierreCajaControllerTest {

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

	// --- Resultado del mes: por fecha del remito, no por fecha de cobro ---

	@Test
	void calculaElResultadoDelMes() throws Exception {
		mockMvc.perform(get("/resultadomensual")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ventasMostrador").value(0.0))
				.andExpect(jsonPath("$.ingresoComercioConsignacion").value(2400.0))
				.andExpect(jsonPath("$.margenProveedorConsignacion").value(1600.0))
				.andExpect(jsonPath("$.gastos").value(1120600.0))
				.andExpect(jsonPath("$.resultadoNeto").value(-1116600.0));
	}

	/** Las ventas de mostrador se suman con lo mismo que ya prueba VentaControllerTest, VentaRepository.totalVendido. */
	@Test
	void sumaLasVentasDeMostradorDelMesPedido() throws Exception {
		mockMvc.perform(post("/ventas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"medioPago\":\"EFECTIVO\",\"items\":[{\"isbn\":\"999\",\"libro\":\"Libro de mostrador\","
						+ "\"cantidad\":2,\"precio\":25000.0}]}"))
				.andExpect(status().isCreated());

		mockMvc.perform(get("/resultadomensual")
				.header("Authorization", "Bearer " + token).param("mes", YearMonth.now().toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ventasMostrador").value(50000.0));
	}

	@Test
	void unMesSinMovimientosDaTodoEnCero() throws Exception {
		mockMvc.perform(get("/resultadomensual")
				.header("Authorization", "Bearer " + token).param("mes", "2025-07"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ventasMostrador").value(0.0))
				.andExpect(jsonPath("$.resultadoNeto").value(0.0));
	}

	@Test
	void aceptaElMesComoYyyyMmODiaCompleto() throws Exception {
		mockMvc.perform(get("/resultadomensual")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12-15"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.ingresoComercioConsignacion").value(2400.0));
	}

	@Test
	void mesInvalidoEsRechazado() throws Exception {
		mockMvc.perform(get("/resultadomensual")
				.header("Authorization", "Bearer " + token).param("mes", "cualquiercosa"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void resultadoMensualRequiereAutenticacion() throws Exception {
		mockMvc.perform(get("/resultadomensual").param("mes", "2025-12"))
				.andExpect(status().isUnauthorized());
	}

	// --- Cierre de caja: por fecha de cobro/pago, nunca por fecha de liquidacion ---

	/**
	 * Sin un cierre anterior no hay de donde partir: vienen los movimientos del mes por cuenta,
	 * pero ni saldo calculado ni diferencia. Antes se comparaba lo contado contra solo los
	 * movimientos del mes, y eso daba "sobra" toda la plata que ya habia el dia 1.
	 */
	@Test
	void sinCierreAnteriorNoHaySaldoNiDiferencia() throws Exception {
		mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.guardado").value(false))
				.andExpect(jsonPath("$.efectivo").doesNotExist())
				.andExpect(jsonPath("$.cierreBase").doesNotExist())
				.andExpect(jsonPath("$.saldoTeorico").doesNotExist())
				.andExpect(jsonPath("$.diferencia").doesNotExist())
				.andExpect(jsonPath("$.cuentas.length()").value(3))
				.andExpect(jsonPath("$.cuentas[0].cuenta").value("EFECTIVO"))
				.andExpect(jsonPath("$.cuentas[0].saldoInicial").doesNotExist());
	}

	/**
	 * El caso que importa: si lo contado cuadra con lo calculado, la diferencia es cero, y el mes
	 * siguiente arranca de lo que se conto (no de cero ni de lo calculado).
	 */
	@Test
	void elSaldoArrancaDeLoContadoEnElCierreAnterior() throws Exception {
		guardar("2025-11-01", 1000.0, 2000.0, 300.0, 50.0);

		String dic = mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andExpect(jsonPath("$.cierreBase").value("2025-11"))
				.andExpect(jsonPath("$.cuentas[0].saldoInicial").value(1000.0))
				.andExpect(jsonPath("$.cuentas[1].saldoInicial").value(2000.0))
				.andExpect(jsonPath("$.cuentas[2].saldoInicial").value(300.0))
				.andReturn().getResponse().getContentAsString();
		double efectivo = numero(dic, "$.cuentas[0].saldoFinal");
		double banco = numero(dic, "$.cuentas[1].saldoFinal");
		double mp = numero(dic, "$.cuentas[2].saldoFinal");
		org.junit.jupiter.api.Assertions.assertEquals(1000.0 + numero(dic, "$.cuentas[0].movimientos"), efectivo, 0.001);
		org.junit.jupiter.api.Assertions.assertEquals(efectivo + banco + mp, numero(dic, "$.saldoTeorico"), 0.001);

		// Cuenta exactamente lo calculado (y unos dolares, que no entran en la cuenta): cuadra.
		guardar("2025-12-01", efectivo, banco, mp, 999.0)
				.andExpect(jsonPath("$.diferencia").value(0.0))
				.andExpect(jsonPath("$.cuentas[0].diferencia").value(0.0));

		// Enero arranca de lo contado en diciembre.
		mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", "2026-01"))
				.andExpect(jsonPath("$.cierreBase").value("2025-12"))
				.andExpect(jsonPath("$.cuentas[0].saldoInicial").value(efectivo))
				.andExpect(jsonPath("$.cuentas[1].saldoInicial").value(banco));

		// Y si en diciembre se conto de menos en efectivo, la diferencia lo dice en esa cuenta.
		guardar("2025-12-01", efectivo - 150.0, banco, mp, 0.0)
				.andExpect(jsonPath("$.diferencia").value(-150.0))
				.andExpect(jsonPath("$.cuentas[0].diferencia").value(-150.0))
				.andExpect(jsonPath("$.cuentas[1].diferencia").value(0.0));
	}

	/** Sin cierre del mes justo anterior, parte del ultimo que haya y suma los meses del medio. */
	@Test
	void sinCierreDelMesAnteriorParteDelUltimoQueHaya() throws Exception {
		guardar("2025-10-01", 500.0, 0.0, 0.0, 0.0);
		String nov = mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", "2025-11"))
				.andReturn().getResponse().getContentAsString();
		mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andExpect(jsonPath("$.cierreBase").value("2025-10"))
				.andExpect(jsonPath("$.cuentas[0].saldoInicial").value(numero(nov, "$.cuentas[0].saldoFinal")));
	}

	private org.springframework.test.web.servlet.ResultActions guardar(String mes, double efectivo, double banco,
			double mp, double dolares) throws Exception {
		return mockMvc.perform(post("/cierrecaja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"mes\":\"" + mes + "\",\"efectivo\":" + efectivo + ",\"banco\":" + banco
						+ ",\"mercadopago\":" + mp + ",\"dolares\":" + dolares + "}"))
				.andExpect(status().isOk());
	}

	private String resultado(String mes) throws Exception {
		return mockMvc.perform(get("/resultadomensual")
				.header("Authorization", "Bearer " + token).param("mes", mes))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private void igual(double esperado, String json, String path) {
		org.junit.jupiter.api.Assertions.assertEquals(esperado, numero(json, path), 0.001, path);
	}

	/**
	 * La cuenta que pidio la libreria: las tres cuentas mas lo que tienen los socios, menos lo que
	 * falta pagar. Natalia retiro 800.000 netos (los tiene ella: suman) y Gabriel puso 297.850,65
	 * (se le deben: restan). La nota de credito suelta de data.sql baja la deuda, y lo vendido de un
	 * proveedor que todavia no facturo cuenta como pendiente de pago.
	 */
	@Test
	void cajaTotalYGananciaTotalAlTerminarElMes() throws Exception {
		guardar("2025-11-01", 1000.0, 2000.0, 300.0, 50.0);
		String cierre = mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andReturn().getResponse().getContentAsString();
		double cajaTotal = numero(cierre, "$.saldoTeorico") + 800000.0 - 297850.65;

		String r = resultado("2025-12");
		igual(numero(cierre, "$.cuentas[0].saldoFinal"), r, "$.posicion.cuentas[0].saldoFinal");
		igual(cajaTotal, r, "$.posicion.cajaTotal");
		igual(-31849.35, r, "$.posicion.facturasPendientes");
		igual(cajaTotal + 31849.35 - 1100.0, r, "$.posicion.gananciaTotal");
		igual(1100.0, r, "$.posicion.sinFacturar"); // Martin Fierro: 2 x 1000 - 45%
		// Los dolares se muestran, pero no se suman a los pesos.
		igual(50.0, r, "$.posicion.dolares");

		// Van todos los socios, tambien los que estan en cero. En noviembre Gabriel no habia puesto nada.
		String noviembre = resultado("2025-11");
		igual(3, noviembre, "$.posicion.socios.length()");
		igual(0.0, noviembre, "$.posicion.socios[0].saldo");
		igual(-800000.0, noviembre, "$.posicion.socios[1].saldo");
		igual(0.0, noviembre, "$.posicion.socios[2].saldo");
	}

	/** Un retiro cambia la plata de lugar, no la hace desaparecer; pagar una factura tampoco cambia la ganancia. */
	@Test
	void retirarOPagarUnaFacturaNoCambiaLaGananciaTotal() throws Exception {
		guardar("2025-11-01", 1000.0, 2000.0, 300.0, 0.0);
		String antes = resultado("2025-12");

		mockMvc.perform(post("/movimientossocio").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"fecha\":\"2025-12-20\",\"socio\":\"SERGIO\",\"tipo\":\"RETIRO\",\"monto\":500.0,"
						+ "\"medioPago\":\"EFECTIVO\"}"))
				.andExpect(status().isCreated());
		String conRetiro = resultado("2025-12");
		igual(numero(antes, "$.posicion.cuentas[0].saldoFinal") - 500.0, conRetiro, "$.posicion.cuentas[0].saldoFinal");
		igual(numero(antes, "$.posicion.cajaTotal"), conRetiro, "$.posicion.cajaTotal");

		String f = mockMvc.perform(post("/facturas").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"FC-POS-1\","
						+ "\"fecha\":\"2025-12-20\",\"monto\":400.0}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		String debiendo = resultado("2025-12");
		double ganancia = numero(antes, "$.posicion.gananciaTotal") - 400.0;
		igual(ganancia, debiendo, "$.posicion.gananciaTotal");

		mockMvc.perform(post("/facturas/" + ((Number) com.jayway.jsonpath.JsonPath.read(f, "$.id")).intValue() + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", "2026-01-05").param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		// Pagada en enero: en diciembre se seguia debiendo, en enero ya no.
		igual(ganancia, resultado("2025-12"), "$.posicion.gananciaTotal");
		String enero = resultado("2026-01");
		igual(numero(antes, "$.posicion.facturasPendientes"), enero, "$.posicion.facturasPendientes");
		igual(ganancia, enero, "$.posicion.gananciaTotal");
	}

	/** Sin saber con cuanto se arranco, un total seria inventado. */
	@Test
	void sinPuntoDePartidaNoHayCajaTotalNiGananciaTotal() throws Exception {
		mockMvc.perform(get("/resultadomensual")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andExpect(jsonPath("$.posicion.conPuntoDePartida").value(false))
				.andExpect(jsonPath("$.posicion.cajaTotal").isEmpty())
				.andExpect(jsonPath("$.posicion.gananciaTotal").isEmpty())
				.andExpect(jsonPath("$.posicion.facturasPendientes").isNumber());
	}

	private double numero(String json, String path) {
		return ((Number) com.jayway.jsonpath.JsonPath.read(json, path)).doubleValue();
	}

	/**
	 * Pagar una factura de COMPRA genera tambien un Gasto (MERCADERIA) por el mismo monto, y el
	 * cierre lo resta por ese gasto: FacturaRepository.totalPagadoEnRango cuenta solo las de
	 * CONSIGNACION a proposito. Si alguno de los dos lados cambia, el pago se resta dos veces (o
	 * ninguna) sin que nada mas falle: el saldo teorico tiene que bajar exactamente una vez.
	 */
	@Test
	void pagarUnaFacturaDeCompraRestaUnaSolaVez() throws Exception {
		String hoy = java.time.LocalDate.now().toString();
		String mes = java.time.YearMonth.now().toString();
		guardar(java.time.YearMonth.now().minusMonths(1) + "-01", 0.0, 0.0, 0.0, 0.0);
		double antes = saldoTeorico(mes);

		String f = mockMvc.perform(post("/facturas")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"tipo\":\"COMPRA\",\"cuentaProveedorId\":1,\"numero\":\"FC-CIERRE-1\","
						+ "\"fecha\":\"" + hoy + "\",\"monto\":400.0}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		int facturaId = ((Number) com.jayway.jsonpath.JsonPath.read(f, "$.id")).intValue();
		mockMvc.perform(post("/facturas/" + facturaId + "/pagar")
				.header("Authorization", "Bearer " + token)
				.param("fechaPago", hoy).param("medioPago", "EFECTIVO"))
				.andExpect(status().isNoContent());

		org.junit.jupiter.api.Assertions.assertEquals(antes - 400.0, saldoTeorico(mes), 0.001);
	}

	private double saldoTeorico(String mes) throws Exception {
		String resp = mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", mes))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return ((Number) com.jayway.jsonpath.JsonPath.read(resp, "$.saldoTeorico")).doubleValue();
	}

	@Test
	void guardaLoContadoSinContarLosDolares() throws Exception {
		mockMvc.perform(post("/cierrecaja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"mes\":\"2025-12-01\",\"efectivo\":700.0,\"banco\":200.0,"
						+ "\"mercadopago\":100.0,\"dolares\":5000.0,\"observaciones\":\"cierre de prueba\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.guardado").value(true))
				.andExpect(jsonPath("$.dolares").value(5000.0))
				.andExpect(jsonPath("$.totalContado").value(1000.0))
				.andExpect(jsonPath("$.cuentas[0].contado").value(700.0));
	}

	/** Guardar el mismo mes dos veces actualiza la fila existente, no crea una segunda. */
	@Test
	void guardarElMismoMesDosVecesActualiza() throws Exception {
		String body1 = "{\"mes\":\"2025-12-01\",\"efectivo\":100.0,\"banco\":0.0,\"mercadopago\":0.0,\"dolares\":0.0}";
		String body2 = "{\"mes\":\"2025-12-15\",\"efectivo\":999.0,\"banco\":0.0,\"mercadopago\":0.0,\"dolares\":0.0}";

		mockMvc.perform(post("/cierrecaja").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content(body1))
				.andExpect(status().isOk());
		mockMvc.perform(post("/cierrecaja").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content(body2))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.efectivo").value(999.0));

		mockMvc.perform(get("/cierrecaja").header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andExpect(jsonPath("$.efectivo").value(999.0));
	}

	@Test
	void guardarSinMesEsRechazado() throws Exception {
		mockMvc.perform(post("/cierrecaja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"efectivo\":100.0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void cierreCajaRequiereAutenticacion() throws Exception {
		mockMvc.perform(get("/cierrecaja").param("mes", "2025-12"))
				.andExpect(status().isUnauthorized());
	}

	// --- Rol contable ------------------------------------------------------------------------

	/** is4xxClientError() y no un codigo fijo: MockMvc da 403 para un rechazo de method security. */
	@Test
	void unVendedorNoPuedeVerElCierreDeCaja() throws Exception {
		mockMvc.perform(get("/cierrecaja").param("mes", "2025-12")
				.header("Authorization", "Bearer " + vendedorToken))
				.andExpect(status().is4xxClientError());
	}

	@Test
	void unContadorSiPuedeVerElCierreDeCaja() throws Exception {
		mockMvc.perform(get("/cierrecaja").param("mes", "2025-12")
				.header("Authorization", "Bearer " + contadorToken))
				.andExpect(status().isOk());
	}
}
