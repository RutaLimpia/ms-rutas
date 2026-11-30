package com.rutalimpia.rutas.service;

import com.rutalimpia.rutas.dto.HojaRutaRequest;
import com.rutalimpia.rutas.dto.ParadaRequest;
import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RutaServiceTest {

    @Mock HojaRutaRepository hojaRutaRepository;
    @Mock ParadaRepository paradaRepository;
    @Mock NotificadorSolicitudes notificador;
    @InjectMocks RutaService service;

    private HojaRuta hojaDe(Long conductorId) {
        HojaRuta h = new HojaRuta();
        h.setId(1L);
        h.setConductorId(conductorId);
        return h;
    }

    private Parada paradaEnHoja1() {
        Parada p = new Parada();
        p.setHojaRutaId(1L);
        return p;
    }

    @Test
    void crearParadaFijaEstadoPendiente() {
        when(hojaRutaRepository.existsById(1L)).thenReturn(true);
        when(paradaRepository.findFirstBySolicitudId(2L)).thenReturn(Optional.empty());
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));

        Parada p = service.crearParada(new ParadaRequest(1L, 2L, "Calle 1", "VIDRIO"));

        assertThat(p.getEstado()).isEqualTo("PENDIENTE");
        assertThat(p.getHojaRutaId()).isEqualTo(1L);
        assertThat(p.getSolicitudId()).isEqualTo(2L);
    }

    @Test
    void crearParadaSinHojaOSinSolicitudLanzaYNoGuarda() {
        assertThatThrownBy(() -> service.crearParada(new ParadaRequest(null, 2L, "Calle 1", "VIDRIO")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.crearParada(new ParadaRequest(1L, null, "Calle 1", "VIDRIO")))
                .isInstanceOf(IllegalArgumentException.class);
        verify(paradaRepository, never()).save(any());
    }

    @Test
    void crearParadaEnHojaInexistenteLanzaYNoGuarda() {
        when(hojaRutaRepository.existsById(999L)).thenReturn(false);

        assertThatThrownBy(() -> service.crearParada(new ParadaRequest(999L, 2L, "Calle 1", "VIDRIO")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Hoja de ruta inexistente: 999");
        verify(paradaRepository, never()).save(any());
    }

    @Test
    void crearParadaRepetidaDevuelveLaExistente() {
        Parada existente = paradaEnHoja1();
        existente.setSolicitudId(2L);
        existente.setEstado("REALIZADA");
        when(hojaRutaRepository.existsById(1L)).thenReturn(true);
        when(paradaRepository.findFirstBySolicitudId(2L)).thenReturn(Optional.of(existente));

        Parada p = service.crearParada(new ParadaRequest(1L, 2L, "Otra calle", "PAPEL"));

        assertThat(p).isSameAs(existente);
        assertThat(p.getEstado()).isEqualTo("REALIZADA");
        verify(paradaRepository, never()).save(any());
    }

    @Test
    void conductorRegistraRealizada() {
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(paradaEnHoja1()));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(3L)));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<Parada> r = service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA");

        assertThat(r.get().getEstado()).isEqualTo("REALIZADA");
    }

    @Test
    void sinEstadoEsNoRealizada() {
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(paradaEnHoja1()));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(3L)));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<Parada> r = service.registrarResultado(3L, "CONDUCTOR", 5L, null);

        assertThat(r.get().getEstado()).isEqualTo("NO_REALIZADA");
    }

    @Test
    void estadoInvalidoLanzaYNoGuarda() {
        assertThatThrownBy(() -> service.registrarResultado(3L, "CONDUCTOR", 5L, "BORRADO"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(paradaRepository, never()).save(any());
    }

    @Test
    void registrarResultadoNotificaEstadoASolicitud() {
        Parada p = paradaEnHoja1();
        p.setSolicitudId(7L);
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(3L)));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));

        service.registrarResultado(3L, "CONDUCTOR", 5L, "NO_REALIZADA");

        verify(notificador).actualizarEstado(7L, "NO_REALIZADA");
    }

    @Test
    void sinSolicitudNoNotifica() {
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(paradaEnHoja1()));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(3L)));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));

        service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA");

        verify(notificador, never()).actualizarEstado(any(), any());
    }

    @Test
    void errorAlNotificarSePropagaParaReintentar() {
        Parada p = paradaEnHoja1();
        p.setSolicitudId(7L);
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(3L)));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new IllegalStateException("solicitudes caído")).when(notificador).actualizarEstado(7L, "REALIZADA");

        assertThatThrownBy(() -> service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void hojaDelMismoDiaSeReutiliza() {
        HojaRuta existente = hojaDe(3L);
        LocalDate hoy = LocalDate.of(2026, 1, 1);
        when(hojaRutaRepository.findFirstByConductorIdAndFecha(3L, hoy)).thenReturn(Optional.of(existente));

        HojaRuta r = service.crearHoja(new HojaRutaRequest(3L, 1L, hoy));

        assertThat(r).isSameAs(existente);
        verify(hojaRutaRepository, never()).save(any(HojaRuta.class));
    }

    @Test
    void paradaAjenaDevuelveVacioYNoGuarda() {
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(paradaEnHoja1()));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(9L)));

        assertThat(service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA")).isEmpty();
        verify(paradaRepository, never()).save(any());
    }

    @Test
    void vecinoRecibe403EnRegistroYHojas() {
        assertThatThrownBy(() -> service.registrarResultado(3L, "VECINO", 5L, "REALIZADA"))
                .isInstanceOf(AccesoDenegadoException.class);
        assertThatThrownBy(() -> service.hojasDeConductor(3L, "VECINO", 3L))
                .isInstanceOf(AccesoDenegadoException.class);
    }

    @Test
    void hojasDeOtroConductorDevuelveListaVacia() {
        assertThat(service.hojasDeConductor(3L, "CONDUCTOR", 9L)).isEmpty();
        verify(hojaRutaRepository, never()).findByConductorId(any());
    }

    @Test
    void conductorVeSusHojas() {
        when(hojaRutaRepository.findByConductorId(3L)).thenReturn(List.of(hojaDe(3L)));

        assertThat(service.hojasDeConductor(3L, "CONDUCTOR", 3L)).hasSize(1);
    }

    @Test
    void paradasDeHojaAjenaOInexistenteDevuelveVacio() {
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(9L)));
        when(hojaRutaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(service.paradasDeHoja(3L, "CONDUCTOR", 1L)).isEmpty();
        assertThat(service.paradasDeHoja(3L, "CONDUCTOR", 99L)).isEmpty();
    }

    @Test
    void registrarResultadoInexistenteDevuelveVacio() {
        when(paradaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(service.registrarResultado(3L, "CONDUCTOR", 99L, "REALIZADA")).isEmpty();
    }
}
