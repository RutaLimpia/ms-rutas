package com.rutalimpia.rutas.service;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Servidor HTTP simulado del JDK: prueba la llamada real sin depender de Flota.
class HttpLiberadorCamionTest {

    private HttpServer server;
    private final AtomicReference<String> metodo = new AtomicReference<>();
    private final AtomicReference<String> ruta = new AtomicReference<>();
    private volatile int statusRespuesta = 200;

    @BeforeEach
    void iniciar() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", ex -> {
            metodo.set(ex.getRequestMethod());
            ruta.set(ex.getRequestURI().getPath());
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

    private HttpLiberadorCamion cliente(String prefijo) {
        return new HttpLiberadorCamion("http://localhost:" + server.getAddress().getPort() + prefijo);
    }

    @Test
    void enviaPostAlEndpointDeLiberar() {
        cliente("").liberar(4L);

        assertThat(metodo.get()).isEqualTo("POST");
        assertThat(ruta.get()).isEqualTo("/v1/flota/camiones/4/liberar");
    }

    @Test
    void sinNadaQueLiberarNoEsUnError() {
        statusRespuesta = 409;

        assertThatCode(() -> cliente("").liberar(4L)).doesNotThrowAnyException();
    }

    @Test
    void errorDeFlotaSePropaga() {
        for (int status : new int[] {404, 500, 503}) {
            statusRespuesta = status;
            assertThatThrownBy(() -> cliente("").liberar(4L)).isInstanceOf(RestClientException.class);
        }
    }

    @Test
    void llamadaQueNoRespondeSeCortaPorTimeout() {
        assertThatThrownBy(() -> cliente("/lento").liberar(4L)).isInstanceOf(RestClientException.class);
    }

    private static void esperar(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
