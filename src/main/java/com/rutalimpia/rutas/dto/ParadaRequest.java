package com.rutalimpia.rutas.dto;

// Solo campos que puede enviar el cliente. El estado lo fija el servicio.
public record ParadaRequest(
        Long hojaRutaId,
        Long solicitudId,
        String direccion,
        String tipoResiduo
) {}
