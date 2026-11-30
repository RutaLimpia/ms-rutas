package com.rutalimpia.rutas.service;

// Comunica a Solicitudes el resultado final del retiro. Llamada interna (red privada).
public interface NotificadorSolicitudes {
    void actualizarEstado(Long solicitudId, String estado);
}
