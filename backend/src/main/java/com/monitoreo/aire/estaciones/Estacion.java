package com.monitoreo.aire.estaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.locationtech.jts.geom.Point;

@Entity
@Table(name = "estacion")
public class Estacion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, unique = true, length = 30)
    private String codigo;
    @Column(nullable = false, length = 150)
    private String nombre;
    private String descripcion;
    @Column(nullable = false, columnDefinition = "geometry(Point,4326)")
    private Point ubicacion;
    @Column(name = "elevacion_msnm")
    private Double elevacion;
    @Column(nullable = false)
    private boolean activa = true;
    @Column(name = "zona_id")
    private Integer zonaId;

    protected Estacion() {}

    public Integer getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public String getDescripcion() { return descripcion; }
    public Point getUbicacion() { return ubicacion; }
    public Double getElevacion() { return elevacion; }
    public boolean isActiva() { return activa; }
    public Integer getZonaId() { return zonaId; }

    void actualizar(String codigo, String nombre, String descripcion, Point ubicacion, Double elevacion, Integer zonaId) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.ubicacion = ubicacion;
        this.elevacion = elevacion;
        this.zonaId = zonaId;
    }

    void setActiva(boolean activa) { this.activa = activa; }
}
