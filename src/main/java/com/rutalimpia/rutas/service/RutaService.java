package com.rutalimpia.rutas.service;

import com.rutalimpia.rutas.dto.HojaRutaRequest;
import com.rutalimpia.rutas.dto.ParadaRequest;
import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class RutaService {

    private static final Set<String> ESTADOS_RESULTADO = Set.of("REALIZADA", "NO_REALIZADA");
    private static final String ROL_CONDUCTOR = "CONDUCTOR";

    private final HojaRutaRepository hojaRutaRepository;
    private final ParadaRepository paradaRepository;
    private final NotificadorSolicitudes notificador;

    public RutaService(HojaRutaRepository hojaRutaRepository, ParadaRepository paradaRepository,
                       NotificadorSolicitudes notificador) {
        this.hojaRutaRepository = hojaRutaRepository;
        this.paradaRepository = paradaRepository;
        this.notificador = notificador;
    }

    // Llamado solo por la Lambda de asignación (red privada, sin ruta de gateway).
    // Una hoja por conductor y día: si ya existe, se reutiliza para agregar la nueva parada.
    public HojaRuta crearHoja(HojaRutaRequest request) {
        return hojaRutaRepository.findFirstByConductorIdAndFecha(request.conductorId(), request.fecha())
                .orElseGet(() -> {
                    HojaRuta hoja = new HojaRuta();
                    hoja.setConductorId(request.conductorId());
                    hoja.setCamionId(request.camionId());
                    hoja.setFecha(request.fecha());
                    return hojaRutaRepository.save(hoja);
                });
    }

    // Llamado solo por la Lambda de asignación (red privada, sin ruta de gateway).
    // Una parada por solicitud: si SQS o la Lambda repiten el mensaje, se devuelve la existente.
    public Parada crearParada(ParadaRequest request) {
        if (request.hojaRutaId() == null || request.solicitudId() == null) {
            throw new IllegalArgumentException("hojaRutaId y solicitudId son obligatorios");
        }
        if (!hojaRutaRepository.existsById(request.hojaRutaId())) {
            throw new IllegalArgumentException("Hoja de ruta inexistente: " + request.hojaRutaId());
        }
        return paradaRepository.findFirstBySolicitudId(request.solicitudId())
                .orElseGet(() -> nuevaParada(request));
    }

    private Parada nuevaParada(ParadaRequest request) {
        Parada parada = new Parada();
        parada.setHojaRutaId(request.hojaRutaId());
        parada.setSolicitudId(request.solicitudId());
        parada.setDireccion(request.direccion());
        parada.setTipoResiduo(request.tipoResiduo());
        parada.setEstado("PENDIENTE");
        return paradaRepository.save(parada);
    }

    // Solo conductores. Hojas ajenas: lista vacía (no se revela nada).
    public List<HojaRuta> hojasDeConductor(Long usuarioId, String rol, Long conductorId) {
        exigirConductor(rol);
        if (!usuarioId.equals(conductorId)) {
            return List.of();
        }
        return hojaRutaRepository.findByConductorId(conductorId);
    }

    // Vacío si la hoja no existe o es de otro conductor.
    public Optional<List<Parada>> paradasDeHoja(Long usuarioId, String rol, Long hojaRutaId) {
        exigirConductor(rol);
        return hojaRutaRepository.findById(hojaRutaId)
                .filter(h -> usuarioId.equals(h.getConductorId()))
                .map(h -> paradaRepository.findByHojaRutaId(hojaRutaId));
    }

    // Sin estado se asume NO_REALIZADA. Otro valor distinto de los dos permitidos se rechaza.
    // Vacío si la parada no existe o su hoja es de otro conductor.
    // Tras guardar, notifica a Solicitudes. Si esa llamada falla, el error sube y el conductor
    // puede reintentar: reenviar el mismo estado es seguro (idempotente).
    public Optional<Parada> registrarResultado(Long usuarioId, String rol, Long id, String estado) {
        exigirConductor(rol);
        String nuevo = estado == null ? "NO_REALIZADA" : estado;
        if (!ESTADOS_RESULTADO.contains(nuevo)) {
            throw new IllegalArgumentException("Estado inválido: " + nuevo);
        }
        Optional<Parada> guardada = paradaRepository.findById(id)
                .filter(p -> hojaRutaRepository.findById(p.getHojaRutaId())
                        .map(h -> usuarioId.equals(h.getConductorId()))
                        .orElse(false))
                .map(p -> {
                    p.setEstado(nuevo);
                    return paradaRepository.save(p);
                });
        guardada.ifPresent(p -> {
            if (p.getSolicitudId() != null) {
                notificador.actualizarEstado(p.getSolicitudId(), nuevo);
            }
        });
        return guardada;
    }

    private void exigirConductor(String rol) {
        if (!ROL_CONDUCTOR.equals(rol)) {
            throw new AccesoDenegadoException();
        }
    }
}
