package com.rutalimpia.rutas.repository;

import com.rutalimpia.rutas.model.HojaRuta;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface HojaRutaRepository extends JpaRepository<HojaRuta, Long> {
    List<HojaRuta> findByConductorId(Long conductorId);
}
