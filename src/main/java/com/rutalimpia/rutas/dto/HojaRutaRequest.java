package com.rutalimpia.rutas.dto;

import java.time.LocalDate;

// Solo campos que puede enviar el cliente. El id lo asigna la BD.
public record HojaRutaRequest(
        Long conductorId,
        Long camionId,
        LocalDate fecha
) {}
