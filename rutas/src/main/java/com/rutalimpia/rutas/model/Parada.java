package com.rutalimpia.rutas.model;


import jakarta.persistence.*;

@Entity
@Table(name = "paradas")
public class Parada {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long hojaRutaId;
    private Long solicitudId;
    private String direccion;
    private String tipoResiduo;
    private String estado; // PENDIENTE, REALIZADA, NO_REALIZADA

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getHojaRutaId() { return hojaRutaId; }
    public void setHojaRutaId(Long hojaRutaId) { this.hojaRutaId = hojaRutaId; }
    public Long getSolicitudId() { return solicitudId; }
    public void setSolicitudId(Long solicitudId) { this.solicitudId = solicitudId; }
    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public String getTipoResiduo() { return tipoResiduo; }
    public void setTipoResiduo(String tipoResiduo) { this.tipoResiduo = tipoResiduo; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
}
