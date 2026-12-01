package com.rutalimpia.rutas.controller;

import com.rutalimpia.rutas.dto.HojaRutaRequest;
import com.rutalimpia.rutas.dto.ParadaRequest;
import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.service.AccesoDenegadoException;
import com.rutalimpia.rutas.service.RutaService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

// X-Usuario-Id y X-Rol los pone API Gateway a partir del JWT validado por el authorizer.
@RestController
@RequestMapping("/v1/rutas")
public class RutaController {

    private static final Logger log = LoggerFactory.getLogger(RutaController.class);

    private final RutaService service;

    public RutaController(RutaService service) {
        this.service = service;
    }

    // Interno: lo invoca la Lambda de asignación.
    @PostMapping("/hojas")
    public HojaRuta crearHoja(@RequestBody HojaRutaRequest request) {
        return service.crearHoja(request);
    }

    @GetMapping("/conductor/{conductorId}/hojas")
    public List<HojaRuta> hojasPorConductor(@RequestHeader("X-Usuario-Id") Long usuarioId,
                                            @RequestHeader("X-Rol") String rol,
                                            @PathVariable Long conductorId) {
        return service.hojasDeConductor(usuarioId, rol, conductorId);
    }

    // Interno: lo invoca la Lambda de asignación.
    @PostMapping("/paradas")
    public Parada crearParada(@RequestBody ParadaRequest request) {
        return service.crearParada(request);
    }

    @GetMapping("/hojas/{hojaRutaId}/paradas")
    public ResponseEntity<List<Parada>> paradasPorHoja(@RequestHeader("X-Usuario-Id") Long usuarioId,
                                                       @RequestHeader("X-Rol") String rol,
                                                       @PathVariable Long hojaRutaId) {
        return service.paradasDeHoja(usuarioId, rol, hojaRutaId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // El conductor registra si el retiro fue realizado o falló
    @PutMapping("/paradas/{id}/resultado")
    public ResponseEntity<?> resultado(@RequestHeader("X-Usuario-Id") Long usuarioId,
                                       @RequestHeader("X-Rol") String rol,
                                       @PathVariable Long id,
                                       @RequestBody Map<String, String> body) {
        return service.registrarResultado(usuarioId, rol, id, body.get("estado"))
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> estadoInvalido(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(AccesoDenegadoException.class)
    public ResponseEntity<Map<String, String>> sinAcceso(AccesoDenegadoException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", e.getMessage()));
    }

    // Flota o Solicitudes no responden o devuelven un error. La parada ya quedó guardada.
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<Map<String, String>> servicioNoDisponible(RestClientException e) {
        log.error("No se pudo completar el resultado: falló la llamada a Flota o a Solicitudes", e);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error",
                "El resultado quedó registrado, pero no se pudo notificar a Solicitudes. "
                        + "Reintente: la operación es segura de repetir."));
    }
}
