package com.rutalimpia.rutas.model;


import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "hojas_ruta")
public class HojaRuta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long conductorId;
    private Long camionId;
    private LocalDate fecha;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getConductorId() { return conductorId; }
    public void setConductorId(Long conductorId) { this.conductorId = conductorId; }
    public Long getCamionId() { return camionId; }
    public void setCamionId(Long camionId) { this.camionId = camionId; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
}
