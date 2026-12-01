package com.rutalimpia.rutas.model;


import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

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
    // true cuando Flota ya recuperó la capacidad que ocupaba este retiro: no se libera dos veces.
    // El valor por defecto en la columna deja en false las filas que ya existían
    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean camionLiberado;

    public boolean isCamionLiberado() { return camionLiberado; }
    public void setCamionLiberado(boolean camionLiberado) { this.camionLiberado = camionLiberado; }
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
