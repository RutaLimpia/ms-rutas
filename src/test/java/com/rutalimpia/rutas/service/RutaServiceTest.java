package com.rutalimpia.rutas.service;

import com.rutalimpia.rutas.dto.HojaRutaRequest;
import com.rutalimpia.rutas.dto.ParadaRequest;
import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RutaServiceTest {

    @Mock HojaRutaRepository hojaRutaRepository;
    @Mock ParadaRepository paradaRepository;
    @Mock NotificadorSolicitudes notificador;
    @Mock LiberadorCamion liberador;
    @InjectMocks RutaService service;

    private HojaRuta hojaDe(Long conductorId) {
        HojaRuta h = new HojaRuta();
        h.setId(1L);
        h.setConductorId(conductorId);
        h.setCamionId(4L);
        return h;
    }

    private Parada paradaEnHoja1() {
        Parada p = new Parada();
        hojaDe(3L).agregarParada(p);
        return p;
    }

    @Test
    void crearParadaFijaEstadoPendiente() {
        HojaRuta hoja = hojaDe(3L);
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hoja));
        when(paradaRepository.findFirstBySolicitudId(2L)).thenReturn(Optional.empty());
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));

        Parada p = service.crearParada(new ParadaRequest(1L, 2L, "Calle 1", "VIDRIO"));

        assertThat(p.getEstado()).isEqualTo("PENDIENTE");
        assertThat(p.getHojaRutaId()).isEqualTo(1L);
        assertThat(p.getHojaRuta()).isSameAs(hoja);
        assertThat(hoja.getParadas()).containsExactly(p);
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
        when(hojaRutaRepository.findById(999L)).thenReturn(Optional.empty());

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
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(3L)));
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
        when(hojaRutaRepository.findFirstByCamionIdAndFecha(4L, hoy)).thenReturn(Optional.of(existente));

        HojaRuta r = service.crearHoja(new HojaRutaRequest(3L, 4L, hoy));

        assertThat(r).isSameAs(existente);
        verify(hojaRutaRepository, never()).save(any(HojaRuta.class));
    }

    @Test
    void hojaCreadaALaVezPorOtraPeticionSeReutiliza() {
        HojaRuta ganadora = hojaDe(3L);
        LocalDate hoy = LocalDate.of(2026, 1, 1);
        when(hojaRutaRepository.findFirstByCamionIdAndFecha(4L, hoy))
                .thenReturn(Optional.empty(), Optional.of(ganadora));
        when(hojaRutaRepository.save(any(HojaRuta.class)))
                .thenThrow(new DataIntegrityViolationException("uk_hoja_camion_fecha"));

        assertThat(service.crearHoja(new HojaRutaRequest(3L, 4L, hoy))).isSameAs(ganadora);
    }

    @Test
    void crearHojaSinCamionLanzaYNoGuarda() {
        assertThatThrownBy(() -> service.crearHoja(new HojaRutaRequest(3L, null, LocalDate.of(2026, 1, 1))))
                .isInstanceOf(IllegalArgumentException.class);
        verify(hojaRutaRepository, never()).save(any(HojaRuta.class));
    }

    private Parada paradaRegistrable() {
        Parada p = paradaEnHoja1();
        p.setSolicitudId(7L);
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(p));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(3L)));
        when(paradaRepository.save(any(Parada.class))).thenAnswer(inv -> inv.getArgument(0));
        return p;
    }

    @Test
    void liberaElCamionDeLaHojaAntesDeNotificar() {
        Parada p = paradaRegistrable();

        service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA");

        InOrder orden = inOrder(paradaRepository, liberador, notificador);
        orden.verify(paradaRepository).save(p);
        orden.verify(liberador).liberar(4L);
        orden.verify(paradaRepository).save(p);
        orden.verify(notificador).actualizarEstado(7L, "REALIZADA");
        assertThat(p.isCamionLiberado()).isTrue();
    }

    @Test
    void liberaUnaSolaVezAunqueSeRepitaElRegistro() {
        paradaRegistrable();

        service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA");
        service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA");
        service.registrarResultado(3L, "CONDUCTOR", 5L, "NO_REALIZADA");

        verify(liberador, times(1)).liberar(4L);
        verify(notificador, times(2)).actualizarEstado(7L, "REALIZADA");
    }

    @Test
    void siFlotaFallaNoMarcaNiNotificaYElReintentoLibera() {
        Parada p = paradaRegistrable();
        doThrow(new IllegalStateException("flota caída")).doNothing().when(liberador).liberar(4L);

        assertThatThrownBy(() -> service.registrarResultado(3L, "CONDUCTOR", 5L, "NO_REALIZADA"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(p.getEstado()).isEqualTo("NO_REALIZADA");
        assertThat(p.isCamionLiberado()).isFalse();
        verify(notificador, never()).actualizarEstado(any(), any());

        service.registrarResultado(3L, "CONDUCTOR", 5L, "NO_REALIZADA");

        assertThat(p.isCamionLiberado()).isTrue();
        verify(liberador, times(2)).liberar(4L);
        verify(notificador).actualizarEstado(7L, "NO_REALIZADA");
    }

    @Test
    void siSolicitudesFallaElReintentoNoLiberaDeNuevo() {
        Parada p = paradaRegistrable();
        doThrow(new IllegalStateException("solicitudes caído")).doNothing()
                .when(notificador).actualizarEstado(7L, "REALIZADA");

        assertThatThrownBy(() -> service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA"))
                .isInstanceOf(IllegalStateException.class);
        service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA");

        assertThat(p.isCamionLiberado()).isTrue();
        verify(liberador, times(1)).liberar(4L);
    }

    @Test
    void paradaAjenaNoLiberaCapacidad() {
        when(paradaRepository.findById(5L)).thenReturn(Optional.of(paradaEnHoja1()));
        when(hojaRutaRepository.findById(1L)).thenReturn(Optional.of(hojaDe(9L)));

        service.registrarResultado(3L, "CONDUCTOR", 5L, "REALIZADA");

        verify(liberador, never()).liberar(any());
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
