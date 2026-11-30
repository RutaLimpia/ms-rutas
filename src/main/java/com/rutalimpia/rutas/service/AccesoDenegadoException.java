package com.rutalimpia.rutas.service;

public class AccesoDenegadoException extends RuntimeException {
    public AccesoDenegadoException() {
        super("Acceso denegado");
    }
}
