package com.rutalimpia.rutas.model;


import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
// Una hoja por camión y día. La restricción lo garantiza aunque dos peticiones lleguen a la vez
@Table(name = "hojas_ruta", uniqueConstraints =
        @UniqueConstraint(name = "uk_hoja_camion_fecha", columnNames = {"camion_id", "fecha"}))
public class HojaRuta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long conductorId;
    private Long camionId;
    private LocalDate fecha;

    // Lado inverso: la FK vive en Parada.hojaRuta. cascade ALL guarda/borra las paradas junto con la hoja
    // y orphanRemoval borra la parada que se quita de la lista. @JsonIgnore corta el ciclo al serializar.
    @OneToMany(mappedBy = "hojaRuta", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    private List<Parada> paradas = new ArrayList<>();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getConductorId() { return conductorId; }
    public void setConductorId(Long conductorId) { this.conductorId = conductorId; }
    public Long getCamionId() { return camionId; }
    public void setCamionId(Long camionId) { this.camionId = camionId; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public List<Parada> getParadas() { return paradas; }

    // Helpers: mantienen sincronizados los dos lados de la relación en memoria.
    public void agregarParada(Parada parada) {
        paradas.add(parada);
        parada.setHojaRuta(this);
    }

    public void quitarParada(Parada parada) {
        paradas.remove(parada);
        parada.setHojaRuta(null);
    }
}
