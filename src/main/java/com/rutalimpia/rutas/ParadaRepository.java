package com.rutalimpia.rutas;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ParadaRepository extends JpaRepository<Parada, Long> {
    List<Parada> findByHojaRutaId(Long hojaRutaId);
}
