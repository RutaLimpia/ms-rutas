package com.rutalimpia.rutas.service;

// Devuelve a Flota la capacidad que ocupaba un retiro ya cerrado. Llamada interna (red privada).
public interface LiberadorCamion {
    void liberar(Long camionId);
}
