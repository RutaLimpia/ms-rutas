package com.rutalimpia.rutas.controller;

import com.rutalimpia.rutas.model.HojaRuta;
import com.rutalimpia.rutas.model.Parada;
import com.rutalimpia.rutas.repository.HojaRutaRepository;
import com.rutalimpia.rutas.repository.ParadaRepository;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/rutas")
public class RutaController {

    private final HojaRutaRepository hojaRutaRepository;
    private final ParadaRepository paradaRepository;

    public RutaController(HojaRutaRepository hojaRutaRepository, ParadaRepository paradaRepository) {
        this.hojaRutaRepository = hojaRutaRepository;
        this.paradaRepository = paradaRepository;
    }

    @PostMapping("/hojas")
    public HojaRuta crearHoja(@RequestBody HojaRuta hoja) {
        return hojaRutaRepository.save(hoja);
    }

    @GetMapping("/conductor/{conductorId}/hojas")
    public List<HojaRuta> hojasPorConductor(@PathVariable Long conductorId) {
        return hojaRutaRepository.findByConductorId(conductorId);
    }

    @PostMapping("/paradas")
    public Parada crearParada(@RequestBody Parada parada) {
        parada.setEstado("PENDIENTE");
        return paradaRepository.save(parada);
    }

    @GetMapping("/hojas/{hojaRutaId}/paradas")
    public List<Parada> paradasPorHoja(@PathVariable Long hojaRutaId) {
        return paradaRepository.findByHojaRutaId(hojaRutaId);
    }

    // El conductor registra si el retiro fue realizado o falló
    @PutMapping("/paradas/{id}/resultado")
    public ResponseEntity<?> resultado(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return paradaRepository.findById(id).map(p -> {
            p.setEstado(body.getOrDefault("estado", "NO_REALIZADA"));
            paradaRepository.save(p);
            return ResponseEntity.ok(p);
        }).orElse(ResponseEntity.notFound().build());
    }
}
