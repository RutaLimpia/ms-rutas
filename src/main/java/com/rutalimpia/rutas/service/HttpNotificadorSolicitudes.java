package com.rutalimpia.rutas.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

@Component
public class HttpNotificadorSolicitudes implements NotificadorSolicitudes {

    private final RestClient client;

    // solicitudes.url (o variable de entorno SOLICITUDES_URL en AWS).
    public HttpNotificadorSolicitudes(@Value("${solicitudes.url:http://localhost:8082}") String url) {
        // Sin timeouts, una respuesta colgada bloquea la petición del conductor.
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    @Override
    public void actualizarEstado(Long solicitudId, String estado) {
        client.put()
                .uri("/v1/solicitudes/{id}/estado", solicitudId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("estado", estado))
                .retrieve()
                .toBodilessEntity();
    }
}
