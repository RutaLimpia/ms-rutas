package com.rutalimpia.rutas;

import com.rutalimpia.rutas.dto.HojaRutaRequest;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;
import com.rutalimpia.rutas.service.RutaService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

// Agrupación de hojas con las consultas y restricciones reales, sobre H2 en memoria.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hojas;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class HojaPorCamionTest {

    private static final LocalDate HOY = LocalDate.of(2026, 1, 1);

    @Autowired RutaService service;
    @Autowired HojaRutaRepository hojas;
    @Autowired ParadaRepository paradas;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void vaciar() {
        paradas.deleteAll();
        hojas.deleteAll();
    }

    private Long hoja(long conductorId, long camionId, LocalDate fecha) {
        return service.crearHoja(new HojaRutaRequest(conductorId, camionId, fecha)).getId();
    }

    @Test
    void elMismoCamionYDiaComparteLaHoja() {
        assertThat(hoja(2L, 1L, HOY)).isEqualTo(hoja(2L, 1L, HOY));
        assertThat(hojas.count()).isEqualTo(1);
    }

    @Test
    void dosCamionesDelMismoConductorElMismoDiaTienenDosHojas() {
        Long primera = hoja(2L, 1L, HOY);
        Long segunda = hoja(2L, 2L, HOY);

        assertThat(segunda).isNotEqualTo(primera);
        assertThat(service.hojasDeConductor(2L, "CONDUCTOR", 2L))
                .extracting(h -> h.getCamionId()).containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void otroDiaTieneOtraHoja() {
        assertThat(hoja(2L, 1L, HOY.plusDays(1))).isNotEqualTo(hoja(2L, 1L, HOY));
    }

    @Test
    void peticionesSimultaneasNoDuplicanLaHoja() {
        CountDownLatch salida = new CountDownLatch(1);
        List<CompletableFuture<Long>> peticiones = IntStream.range(0, 8)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    try {
                        salida.await();
                    } catch (InterruptedException e) {
                        throw new IllegalStateException(e);
                    }
                    return hoja(2L, 1L, HOY);
                }))
                .toList();
        salida.countDown();

        assertThat(peticiones.stream().map(CompletableFuture::join).distinct()).hasSize(1);
        assertThat(hojas.count()).isEqualTo(1);
    }

    // Las paradas anteriores a la columna deben quedar en false, nunca en NULL.
    @Test
    void camionLiberadoEsFalsePorDefecto() {
        Long hojaId = hoja(2L, 1L, HOY);
        jdbc.update("insert into paradas (hoja_ruta_id, solicitud_id, estado) values (?, 1, 'PENDIENTE')", hojaId);

        assertThat(paradas.findAll()).singleElement().extracting(Parada::isCamionLiberado).isEqualTo(false);
    }
}
