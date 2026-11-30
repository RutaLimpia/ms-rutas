package com.rutalimpia.rutas.service;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Servidor HTTP simulado del JDK: prueba la llamada real sin depender de Solicitudes.
class HttpNotificadorSolicitudesTest {

    private HttpServer server;
    private final AtomicReference<String> metodo = new AtomicReference<>();
    private final AtomicReference<String> ruta = new AtomicReference<>();
    private final AtomicReference<String> cuerpo = new AtomicReference<>();
    private volatile int statusRespuesta = 200;

    @BeforeEach
    void iniciar() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", ex -> {
            metodo.set(ex.getRequestMethod());
            ruta.set(ex.getRequestURI().getPath());
            cuerpo.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (ex.getRequestURI().getPath().startsWith("/lento")) {
                esperar(6000);
            }
            ex.sendResponseHeaders(statusRespuesta, -1);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void detener() {
        server.stop(0);
    }

    private HttpNotificadorSolicitudes cliente() {
        return new HttpNotificadorSolicitudes("http://localhost:" + server.getAddress().getPort());
    }

    @Test
    void enviaPutConEstadoAlEndpointInterno() {
        cliente().actualizarEstado(7L, "REALIZADA");

        assertThat(metodo.get()).isEqualTo("PUT");
        assertThat(ruta.get()).isEqualTo("/v1/solicitudes/7/estado");
        assertThat(cuerpo.get()).contains("\"estado\":\"REALIZADA\"");
    }

    private static void esperar(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void llamadaQueNoRespondeSeCortaPorTimeout() {
        String base = "http://localhost:" + server.getAddress().getPort() + "/lento";
        HttpNotificadorSolicitudes lento = new HttpNotificadorSolicitudes(base);

        assertThatThrownBy(() -> lento.actualizarEstado(7L, "REALIZADA"))
                .isInstanceOf(RestClientException.class);
    }

    @Test
    void errorDeSolicitudesSePropaga() {
        statusRespuesta = 500;

        assertThatThrownBy(() -> cliente().actualizarEstado(7L, "NO_REALIZADA"))
                .isInstanceOf(RestClientException.class);
    }
}
