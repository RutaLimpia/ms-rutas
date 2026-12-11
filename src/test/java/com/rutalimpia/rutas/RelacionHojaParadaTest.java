package com.rutalimpia.rutas;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rutalimpia.rutas.dto.HojaRutaRequest;
import com.rutalimpia.rutas.dto.ParadaRequest;
import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;
import com.rutalimpia.rutas.service.RutaService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// Relación HojaRuta 1 ── N Parada con JPA real sobre H2 (open-in-view desactivado, como en producción).
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:relacion;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class RelacionHojaParadaTest {

    private static final LocalDate HOY = LocalDate.of(2026, 1, 1);

    @Autowired RutaService service;
    @Autowired HojaRutaRepository hojas;
    @Autowired ParadaRepository paradas;
    @Autowired TransactionTemplate tx;
    @Autowired ObjectMapper json;

    @BeforeEach
    void vaciar() {
        paradas.deleteAll();
        hojas.deleteAll();
    }

    private static Parada parada(long solicitudId) {
        Parada p = new Parada();
        p.setSolicitudId(solicitudId);
        p.setDireccion("Calle " + solicitudId);
        p.setEstado("PENDIENTE");
        return p;
    }

    @Test
    void agregarParadaDejaCoherentesAmbosLados() {
        HojaRuta hoja = new HojaRuta();
        Parada a = parada(1L);
        Parada b = parada(2L);

        hoja.agregarParada(a);
        hoja.agregarParada(b);

        assertThat(hoja.getParadas()).containsExactly(a, b);
        assertThat(a.getHojaRuta()).isSameAs(hoja);
        assertThat(b.getHojaRuta()).isSameAs(hoja);
    }

    @Test
    void quitarParadaDesenlazaAmbosLados() {
        HojaRuta hoja = new HojaRuta();
        Parada a = parada(1L);
        hoja.agregarParada(a);

        hoja.quitarParada(a);

        assertThat(hoja.getParadas()).isEmpty();
        assertThat(a.getHojaRuta()).isNull();
        assertThat(a.getHojaRutaId()).isNull();
    }

    @Test
    void guardarLaHojaGuardaSusParadasPorCascada() {
        HojaRuta hoja = new HojaRuta();
        hoja.setConductorId(2L);
        hoja.setCamionId(1L);
        hoja.setFecha(HOY);
        hoja.agregarParada(parada(1L));
        hoja.agregarParada(parada(2L));

        Long hojaId = hojas.save(hoja).getId();

        // Se relee en otra transacción: el estado viene de la BD, no de la memoria
        tx.executeWithoutResult(s -> {
            HojaRuta leida = hojas.findById(hojaId).orElseThrow();
            assertThat(leida.getParadas()).hasSize(2)
                    .allSatisfy(p -> assertThat(p.getHojaRuta()).isSameAs(leida))
                    .extracting(Parada::getHojaRutaId).containsOnly(hojaId);
        });
        assertThat(paradas.findByHojaRuta_Id(hojaId)).extracting(Parada::getSolicitudId)
                .containsExactlyInAnyOrder(1L, 2L);
    }

    @Test
    void quitarUnaParadaDeLaHojaLaBorraDeLaBd() {
        HojaRuta hoja = new HojaRuta();
        hoja.setConductorId(2L);
        hoja.setCamionId(1L);
        hoja.setFecha(HOY);
        hoja.agregarParada(parada(1L));
        hoja.agregarParada(parada(2L));
        Long hojaId = hojas.save(hoja).getId();

        tx.executeWithoutResult(s -> {
            HojaRuta h = hojas.findById(hojaId).orElseThrow();
            h.quitarParada(h.getParadas().get(0));
        });

        assertThat(paradas.findByHojaRuta_Id(hojaId)).hasSize(1);
        assertThat(paradas.count()).isEqualTo(1);
    }

    @Test
    void crearParadaPorElServicioLaEnlazaALaHoja() {
        Long hojaId = service.crearHoja(new HojaRutaRequest(2L, 1L, HOY)).getId();

        Parada creada = service.crearParada(new ParadaRequest(hojaId, 10L, "Calle 10", "VIDRIO"));

        assertThat(creada.getHojaRutaId()).isEqualTo(hojaId);
        assertThat(paradas.findByHojaRuta_Id(hojaId)).extracting(Parada::getId).containsExactly(creada.getId());
        // La relación inversa también se ve desde la hoja
        tx.executeWithoutResult(s ->
                assertThat(hojas.findById(hojaId).orElseThrow().getParadas())
                        .extracting(Parada::getSolicitudId).containsExactly(10L));
    }

    // Fuera de una transacción y sin open-in-view: no debe haber LazyInitializationException ni ciclos,
    // y el JSON mantiene "hojaRutaId" (contrato con ms-asignacion, ms-solicitudes y Postman).
    @Test
    void elJsonExponeHojaRutaIdSinCiclosNiCargaPerezosa() throws Exception {
        Long hojaId = service.crearHoja(new HojaRutaRequest(2L, 1L, HOY)).getId();
        service.crearParada(new ParadaRequest(hojaId, 10L, "Calle 10", "VIDRIO"));

        List<Parada> delServicio = service.paradasDeHoja(2L, "CONDUCTOR", hojaId).orElseThrow();
        JsonNode nodo = json.readTree(json.writeValueAsString(delServicio)).get(0);

        assertThat(nodo.get("hojaRutaId").asLong()).isEqualTo(hojaId);
        assertThat(nodo.has("hojaRuta")).isFalse();

        JsonNode hoja = json.readTree(json.writeValueAsString(service.hojasDeConductor(2L, "CONDUCTOR", 2L))).get(0);
        assertThat(hoja.has("paradas")).isFalse();
        assertThat(hoja.get("camionId").asLong()).isEqualTo(1L);
    }

    // Parada leída sin transacción: hojaRuta es un proxy LAZY y getHojaRutaId() no debe cargarlo
    // (si lo cargara, aquí saltaría LazyInitializationException).
    @Test
    void hojaRutaIdSeLeeDelProxyPerezosoSinSesion() {
        Long hojaId = service.crearHoja(new HojaRutaRequest(2L, 1L, HOY)).getId();
        Long paradaId = service.crearParada(new ParadaRequest(hojaId, 10L, "Calle 10", "VIDRIO")).getId();

        Parada leida = paradas.findById(paradaId).orElseThrow();

        assertThat(leida.getHojaRutaId()).isEqualTo(hojaId);
    }
}
