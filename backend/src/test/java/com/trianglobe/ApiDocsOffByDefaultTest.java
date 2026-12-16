package com.trianglobe;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Without the dev profile (i.e. in production) neither the OpenAPI document nor Swagger UI is served. */
@AutoConfigureMockMvc
class ApiDocsOffByDefaultTest extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mvc;

	@Test
	void openApiDocumentIsNotServed() throws Exception {
		mvc.perform(get("/v3/api-docs")).andExpect(status().isNotFound());
	}

	@Test
	void swaggerUiIsNotServed() throws Exception {
		mvc.perform(get("/swagger-ui.html")).andExpect(status().isNotFound());
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
	}
}
