package com.rutalimpia.rutas.repository;

import com.rutalimpia.rutas.model.Parada;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ParadaRepository extends JpaRepository<Parada, Long> {
    List<Parada> findByHojaRuta_Id(Long hojaRutaId);
    Optional<Parada> findFirstBySolicitudId(Long solicitudId);
}
