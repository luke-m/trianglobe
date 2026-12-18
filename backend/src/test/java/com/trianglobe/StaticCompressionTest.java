package com.trianglobe;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Spec 004 T7: the frontend's JavaScript (three.js, ~2 MB) and the country borders
 * (JSON, ~0.5 MB) are served gzip-compressed by the embedded server. Needs a real
 * server: MockMvc bypasses Tomcat, where compression happens. The probe files live
 * in src/test/resources/static, since the real frontend is only copied in by the
 * Docker build.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class StaticCompressionTest extends PostgresIntegrationTest {

	@LocalServerPort
	private int port;

	@ParameterizedTest
	@ValueSource(strings = { "/compression-probe.js", "/compression-probe.json" })
	void staticFrontendFilesAreServedGzipped(String path) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Accept-Encoding", "gzip")
				.build();

		HttpResponse<byte[]> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofByteArray());

		assertThat(response.statusCode()).isEqualTo(200);
		assertThat(response.headers().firstValue("Content-Encoding")).hasValue("gzip");
	}
}
