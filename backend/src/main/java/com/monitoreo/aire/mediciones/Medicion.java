package com.monitoreo.aire.mediciones;

import java.time.LocalDateTime;
import com.monitoreo.aire.estaciones.Estacion;
import com.monitoreo.aire.seguridad.Usuario;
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
@Table(name = "medicion")
public class Medicion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estacion_id", nullable = false)
    private Estacion estacion;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contaminante_id", nullable = false)
    private Contaminante contaminante;
    @Column(nullable = false)
    private double valor;
    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "registrado_por", updatable = false)
    private Usuario registradoPor;

    protected Medicion() {}

    void actualizar(Estacion estacion, Contaminante contaminante, double valor, LocalDateTime fechaHora) {
        this.estacion = estacion;
        this.contaminante = contaminante;
        this.valor = valor;
        this.fechaHora = fechaHora;
    }

    void setRegistradoPor(Usuario usuario) { this.registradoPor = usuario; }
    public Long getId() { return id; }
    public Estacion getEstacion() { return estacion; }
    public Contaminante getContaminante() { return contaminante; }
    public double getValor() { return valor; }
    public LocalDateTime getFechaHora() { return fechaHora; }
    public Usuario getRegistradoPor() { return registradoPor; }
}
