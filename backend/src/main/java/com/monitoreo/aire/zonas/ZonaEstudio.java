package com.monitoreo.aire.zonas;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.locationtech.jts.geom.Polygon;

@Entity
@Table(name = "zona_estudio")
public class ZonaEstudio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;
    @Column(nullable = false, length = 150)
    private String nombre;
    private String descripcion;
    @Column(nullable = false, columnDefinition = "geometry(Polygon,4326)")
    private Polygon poligono;

    protected ZonaEstudio() {}
    Integer getId() { return id; }
    String getNombre() { return nombre; }
    String getDescripcion() { return descripcion; }
    Polygon getPoligono() { return poligono; }
    void actualizar(String nombre, String descripcion, Polygon poligono) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.poligono = poligono;
    }
}
