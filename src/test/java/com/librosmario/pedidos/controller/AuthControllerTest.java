package com.librosmario.pedidos.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
public class AuthControllerTest {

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

	@Test
	void loginWithValidCredentials() throws Exception {
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"usernameOrEmail\":\"test\",\"password\":\"12345678\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.accessToken").isNotEmpty())
				.andExpect(jsonPath("$.tokenType").value("Bearer"));
	}

	@Test
	void loginWithInvalidCredentials() throws Exception {
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"usernameOrEmail\":\"test\",\"password\":\"wrongpassword\"}"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void signupNewUser() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"New User\",\"username\":\"newuser\",\"email\":\"newuser@test.com\",\"password\":\"12345678\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true));
	}

	@Test
	void signupDuplicateUsername() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Duplicate\",\"username\":\"test\",\"email\":\"other@test.com\",\"password\":\"12345678\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.success").value(false));
	}

	/** Sin roles en el pedido, ROLE_USER sola -- el comportamiento de siempre. */
	@Test
	void signupSinRolesQuedaConRoleUserSola() throws Exception {
		String response = mockMvc.perform(post("/api/auth/signup")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Sin Rol\",\"username\":\"sinrol\",\"email\":\"sinrol@test.com\",\"password\":\"12345678\"}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		mockMvc.perform(get("/api/admin/users")
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$[?(@.username == 'sinrol')].roles[0]").value("ROLE_USER"));
	}

	/** El reclamo real: se puede crear un usuario con mas de un rol de entrada (ej. admin y contable). */
	@Test
	void signupConVariosRoles() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Contador Nuevo\",\"username\":\"contadornuevo\",\"email\":\"contadornuevo@test.com\","
						+ "\"password\":\"12345678\",\"roles\":[\"ROLE_ADMIN\",\"ROLE_CONTABLE\"]}"))
				.andExpect(status().isCreated());

		String response = mockMvc.perform(get("/api/admin/users")
				.header("Authorization", "Bearer " + token))
				.andReturn().getResponse().getContentAsString();
		String id = response.replaceAll(".*\"id\":(\\d+),\"name\":\"Contador Nuevo\".*", "$1");

		mockMvc.perform(get("/api/admin/users/" + id)
				.header("Authorization", "Bearer " + token))
				.andExpect(jsonPath("$.roles.length()").value(2))
				.andExpect(jsonPath("$.roles", org.hamcrest.Matchers.containsInAnyOrder("ROLE_ADMIN", "ROLE_CONTABLE")));
	}

	@Test
	void signupConRolInvalidoEsRechazado() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"Rol Invalido\",\"username\":\"rolinvalido\",\"email\":\"rolinvalido@test.com\","
						+ "\"password\":\"12345678\",\"roles\":[\"ROLE_LO_QUE_SEA\"]}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	void signupWithoutAuth() throws Exception {
		mockMvc.perform(post("/api/auth/signup")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"No Auth\",\"username\":\"noauth\",\"email\":\"noauth@test.com\",\"password\":\"12345678\"}"))
				.andExpect(status().isUnauthorized());
	}
}
