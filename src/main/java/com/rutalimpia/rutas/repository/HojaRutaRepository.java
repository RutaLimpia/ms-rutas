package com.rutalimpia.rutas.repository;

import com.rutalimpia.rutas.model.HojaRuta;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HojaRutaRepository extends JpaRepository<HojaRuta, Long> {
    List<HojaRuta> findByConductorId(Long conductorId);

    Optional<HojaRuta> findFirstByConductorIdAndFecha(Long conductorId, LocalDate fecha);
}
