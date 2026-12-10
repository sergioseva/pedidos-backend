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

	@Test
	void sinNadaCargadoElCierreVieneVacioPeroConElCalculo() throws Exception {
		mockMvc.perform(get("/cierrecaja")
				.header("Authorization", "Bearer " + token).param("mes", "2025-12"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.guardado").value(false))
				.andExpect(jsonPath("$.efectivo").doesNotExist())
				.andExpect(jsonPath("$.saldoTeorico").value(-818749.35));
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
	void guardaLoContadoYCalculaLaDiferencia() throws Exception {
		mockMvc.perform(post("/cierrecaja")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"mes\":\"2025-12-01\",\"efectivo\":-700000.0,\"banco\":0.0,"
						+ "\"mercadopago\":0.0,\"dolares\":0.0,\"observaciones\":\"cierre de prueba\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.guardado").value(true))
				.andExpect(jsonPath("$.totalContado").value(-700000.0))
				.andExpect(jsonPath("$.diferencia").value(118749.35));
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
