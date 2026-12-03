package com.librosmario.pedidos;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

/**
 * MockMvc nunca hubiera atrapado este bug: no pasa por un socket real, asi que no reproduce como
 * Tomcat redespacha internamente un response.sendError(...) (lo que hace
 * ResponseStatusExceptionResolver con cualquier @ResponseStatus, como BadRequestException) como
 * un request de tipo ERROR hacia /error. Ese redespacho interno llegaba sin el header
 * Authorization, asi que "anyRequest().authenticated()" lo rechazaba y el 401 resultante pisaba
 * el 400 real -- en CUALQUIER POST/PUT/DELETE que tirara un BadRequestException, no solo en
 * facturas. Este test usa TestRestTemplate (socket real) a proposito, para que una regresion de
 * SecurityConfig.dispatcherTypeMatchers(DispatcherType.ERROR) se note.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Transactional
public class SecurityErrorDispatchTest {

	@Autowired
	private TestRestTemplate restTemplate;

	private String token() {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		HttpEntity<String> pedido = new HttpEntity<>(
				"{\"usernameOrEmail\":\"test\",\"password\":\"12345678\"}", headers);
		ResponseEntity<String> respuesta = restTemplate.postForEntity("/api/auth/login", pedido, String.class);
		return JsonPath.read(respuesta.getBody(), "$.accessToken");
	}

	/**
	 * Un gasto con monto invalido tira BadRequestException (400). Sobre un socket real, antes de
	 * la correccion, esto llegaba como 401 "Full authentication is required" en vez del 400 con
	 * el mensaje real -- exactamente lo que el usuario veia al tratar de corregir una factura.
	 */
	@Test
	void unErrorDeValidacionEnUnPostLlegaComo400YNoComo401() {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.setBearerAuth(token());
		HttpEntity<String> pedido = new HttpEntity<>(
				"{\"fecha\":\"2026-12-03\",\"categoria\":\"OTROS\",\"monto\":-5.0,\"detalle\":\"test\"}", headers);

		ResponseEntity<String> respuesta = restTemplate.postForEntity("/gastos", pedido, String.class);

		assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(respuesta.getBody()).contains("mayor a cero");
	}
}
