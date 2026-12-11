package com.rutalimpia.rutas.controller;

import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;
import com.rutalimpia.rutas.service.LiberadorCamion;
import com.rutalimpia.rutas.service.NotificadorSolicitudes;
import com.rutalimpia.rutas.service.RutaService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.client.ResourceAccessException;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Controller y servicio reales; repositorios y clientes de Flota y Solicitudes simulados.
@WebMvcTest(RutaController.class)
@Import(RutaService.class)
class RutaControllerTest {

    private static final String MENSAJE_503 =
            "El resultado quedó registrado, pero no se pudo notificar a Solicitudes. "
                    + "Reintente: la operación es segura de repetir.";

    @Autowired MockMvc mvc;
    @MockitoBean HojaRutaRepository hojaRutaRepository;
    @MockitoBean ParadaRepository paradaRepository;
    @MockitoBean NotificadorSolicitudes notificador;
    @MockitoBean LiberadorCamion liberador;

    // Parada 5, de la solicitud 7, en la hoja del camión 4 y del conductor 3.
    private Parada paradaRegistrable() {
        HojaRuta hoja = new HojaRuta();
        hoja.setId(1L);
        hoja.setConductorId(3L);
        hoja.setCamionId(4L);
        Parada parada = new Parada();
        hoja.agregarParada(parada);
        parada.setSolicitudId(7L);
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(parada));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hoja));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));
        return parada;
    }

    private ResultActions registrar(String estado) throws Exception {
        return mvc.perform(put("/v1/rutas/paradas/5/resultado")
                .header("X-Usuario-Id", "3")
                .header("X-Rol", "CONDUCTOR")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"" + estado + "\"}"));
    }

    @Test
    void falloAlNotificarResponde503() throws Exception {
        paradaRegistrable();
        doThrow(new ResourceAccessException("Connect timed out"))
                .when(notificador).actualizarEstado(7L, "REALIZADA");

        registrar("REALIZADA")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value(MENSAJE_503));
    }

    @Test
    void siFlotaFallaResponde503YElReintentoLibera() throws Exception {
        paradaRegistrable();
        doThrow(new ResourceAccessException("Connection refused")).doNothing().when(liberador).liberar(4L);

        registrar("NO_REALIZADA")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value(MENSAJE_503));
        verify(notificador, never()).actualizarEstado(any(), any());

        registrar("NO_REALIZADA")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.camionLiberado").value(true))
                .andExpect(jsonPath("$.hojaRutaId").value(1))
                .andExpect(jsonPath("$.hojaRuta").doesNotExist());
        verify(liberador, times(2)).liberar(4L);
        verify(notificador).actualizarEstado(7L, "NO_REALIZADA");
    }

    @Test
    void repetirElPutLiberaUnaSolaVez() throws Exception {
        paradaRegistrable();
        doNothing().when(liberador).liberar(4L);

        registrar("REALIZADA").andExpect(status().isOk());
        registrar("REALIZADA").andExpect(status().isOk());

        verify(liberador, times(1)).liberar(4L);
    }
}
