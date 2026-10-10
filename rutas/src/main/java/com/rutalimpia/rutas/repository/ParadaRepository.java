package com.rutalimpia.rutas.repository;

import com.rutalimpia.rutas.model.Parada;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ParadaRepository extends JpaRepository<Parada, Long> {
    List<Parada> findByHojaRutaId(Long hojaRutaId);
}
