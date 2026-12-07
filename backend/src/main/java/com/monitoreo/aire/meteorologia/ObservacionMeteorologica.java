package com.monitoreo.aire.meteorologia;

import java.time.LocalDateTime;
import com.monitoreo.aire.estaciones.Estacion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "observacion_meteorologica")
public class ObservacionMeteorologica {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estacion_id", nullable = false)
    private Estacion estacion;
    @Column(name = "temperatura_c")
    private Double temperatura;
    @Column(name = "viento_velocidad_ms")
    private Double velocidadViento;
    @Column(name = "viento_direccion_grados")
    private Double direccionViento;
    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;

    protected ObservacionMeteorologica() {}

    void actualizar(Estacion estacion, Double temperatura, Double velocidad, Double direccion, LocalDateTime fechaHora) {
        this.estacion = estacion;
        this.temperatura = temperatura;
        this.velocidadViento = velocidad;
        this.direccionViento = direccion;
        this.fechaHora = fechaHora;
    }

    public Long getId() { return id; }
    public Estacion getEstacion() { return estacion; }
    public Double getTemperatura() { return temperatura; }
    public Double getVelocidadViento() { return velocidadViento; }
    public Double getDireccionViento() { return direccionViento; }
    public LocalDateTime getFechaHora() { return fechaHora; }
}
