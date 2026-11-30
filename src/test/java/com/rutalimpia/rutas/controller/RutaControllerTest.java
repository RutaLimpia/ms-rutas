package com.rutalimpia.rutas.controller;

import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;
import com.rutalimpia.rutas.service.NotificadorSolicitudes;
import com.rutalimpia.rutas.service.RutaService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.ResourceAccessException;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Controller y servicio reales; repositorios y notificador simulados.
@WebMvcTest(RutaController.class)
@Import(RutaService.class)
class RutaControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean HojaRutaRepository hojaRutaRepository;
    @MockitoBean ParadaRepository paradaRepository;
    @MockitoBean NotificadorSolicitudes notificador;

    @Test
    void falloAlNotificarResponde503() throws Exception {
        HojaRuta hoja = new HojaRuta();
        hoja.setConductorId(3L);
        Parada parada = new Parada();
        parada.setHojaRutaId(1L);
        parada.setSolicitudId(7L);
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(parada));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hoja));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new ResourceAccessException("Connect timed out"))
                .when(notificador).actualizarEstado(7L, "REALIZADA");

        mvc.perform(put("/v1/rutas/paradas/5/resultado")
                        .header("X-Usuario-Id", "3")
                        .header("X-Rol", "CONDUCTOR")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"REALIZADA\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value(
                        "El resultado quedó registrado, pero no se pudo notificar a Solicitudes. "
                                + "Reintente: la operación es segura de repetir."));
    }
}
