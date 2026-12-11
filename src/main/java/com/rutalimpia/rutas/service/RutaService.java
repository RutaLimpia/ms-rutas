package com.rutalimpia.rutas.service;

import com.rutalimpia.rutas.dto.HojaRutaRequest;
import com.rutalimpia.rutas.dto.ParadaRequest;
import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final LiberadorCamion liberador;

    public RutaService(HojaRutaRepository hojaRutaRepository, ParadaRepository paradaRepository,
                       NotificadorSolicitudes notificador, LiberadorCamion liberador) {
        this.hojaRutaRepository = hojaRutaRepository;
        this.paradaRepository = paradaRepository;
        this.notificador = notificador;
        this.liberador = liberador;
    }

    // Llamado solo por la Lambda de asignación (red privada, sin ruta de gateway).
    // Una hoja por camión y día: si ya existe, se reutiliza para agregar la nueva parada.
    public HojaRuta crearHoja(HojaRutaRequest request) {
        if (request.camionId() == null || request.conductorId() == null || request.fecha() == null) {
            throw new IllegalArgumentException("conductorId, camionId y fecha son obligatorios");
        }
        return hojaRutaRepository.findFirstByCamionIdAndFecha(request.camionId(), request.fecha())
                .orElseGet(() -> nuevaHoja(request));
    }

    private HojaRuta nuevaHoja(HojaRutaRequest request) {
        HojaRuta hoja = new HojaRuta();
        hoja.setConductorId(request.conductorId());
        hoja.setCamionId(request.camionId());
        hoja.setFecha(request.fecha());
        try {
            return hojaRutaRepository.save(hoja);
        } catch (DataIntegrityViolationException e) {
            // Otra petición creó la hoja de este camión y día al mismo tiempo: se usa esa
            return hojaRutaRepository.findFirstByCamionIdAndFecha(request.camionId(), request.fecha())
                    .orElseThrow(() -> e);
        }
    }

    // Llamado solo por la Lambda de asignación (red privada, sin ruta de gateway).
    // Una parada por solicitud: si SQS o la Lambda repiten el mensaje, se devuelve la existente.
    // @Transactional: la hoja y su colección de paradas quedan gestionadas mientras se enlaza la parada.
    @Transactional
    public Parada crearParada(ParadaRequest request) {
        if (request.hojaRutaId() == null || request.solicitudId() == null) {
            throw new IllegalArgumentException("hojaRutaId y solicitudId son obligatorios");
        }
        HojaRuta hoja = hojaRutaRepository.findById(request.hojaRutaId())
                .orElseThrow(() -> new IllegalArgumentException("Hoja de ruta inexistente: " + request.hojaRutaId()));
        return paradaRepository.findFirstBySolicitudId(request.solicitudId())
                .orElseGet(() -> nuevaParada(hoja, request));
    }

    private Parada nuevaParada(HojaRuta hoja, ParadaRequest request) {
        Parada parada = new Parada();
        hoja.agregarParada(parada);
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
                .map(h -> paradaRepository.findByHojaRuta_Id(hojaRutaId));
    }

    // Sin estado se asume NO_REALIZADA. Otro valor distinto de los dos permitidos se rechaza.
    // Vacío si la parada no existe o su hoja es de otro conductor.
    // Orden: 1) guarda el estado, 2) libera la capacidad del camión de la hoja, si no se había
    // liberado, y 3) notifica a Solicitudes. Si Flota o Solicitudes fallan, el error sube y el
    // conductor puede reintentar: el reintento completa lo que falte sin liberar dos veces.
    public Optional<Parada> registrarResultado(Long usuarioId, String rol, Long id, String estado) {
        exigirConductor(rol);
        String nuevo = estado == null ? "NO_REALIZADA" : estado;
        if (!ESTADOS_RESULTADO.contains(nuevo)) {
            throw new IllegalArgumentException("Estado inválido: " + nuevo);
        }
        Optional<Parada> parada = paradaRepository.findById(id);
        Optional<HojaRuta> hojaPropia = parada
                .flatMap(p -> hojaRutaRepository.findById(p.getHojaRutaId()))
                .filter(h -> usuarioId.equals(h.getConductorId()));
        if (hojaPropia.isEmpty()) {
            return Optional.empty();
        }
        Parada p = parada.get();
        p.setEstado(nuevo);
        p = paradaRepository.save(p);

        Long camionId = hojaPropia.get().getCamionId();
        if (!p.isCamionLiberado() && camionId != null) {
            liberador.liberar(camionId);
            p.setCamionLiberado(true);
            p = paradaRepository.save(p);
        }
        if (p.getSolicitudId() != null) {
            notificador.actualizarEstado(p.getSolicitudId(), nuevo);
        }
        return Optional.of(p);
    }

    private void exigirConductor(String rol) {
        if (!ROL_CONDUCTOR.equals(rol)) {
            throw new AccesoDenegadoException();
        }
    }
}
