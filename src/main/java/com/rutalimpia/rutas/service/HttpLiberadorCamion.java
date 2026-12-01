package com.rutalimpia.rutas.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Component
public class HttpLiberadorCamion implements LiberadorCamion {

    private static final Logger log = LoggerFactory.getLogger(HttpLiberadorCamion.class);

    private final RestClient client;

    // flota.url (variable de entorno FLOTA_URL en Docker y AWS).
    public HttpLiberadorCamion(@Value("${flota.url:http://localhost:8083}") String url) {
        // Sin timeouts, una respuesta colgada bloquea la petición del conductor.
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    // 409: el camión no tiene retiros que liberar. No es un fallo (no queda nada por hacer),
    // así que no se reintenta. Cualquier otro error sube como RestClientException.
    @Override
    public void liberar(Long camionId) {
        client.post()
                .uri("/v1/flota/camiones/{id}/liberar", camionId)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.CONFLICT.value(),
                        (request, response) -> log.warn("Flota no tenía retiros que liberar en el camión {}", camionId))
                .toBodilessEntity();
    }
}
