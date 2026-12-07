package com.monitoreo.aire.mediciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "contaminante")
public class Contaminante {
    @Id
    private Integer id;
    @Column(nullable = false)
    private String codigo;
    @Column(nullable = false)
    private String nombre;
    @Column(nullable = false)
    private String unidad;

    protected Contaminante() {}

    public Integer getId() { return id; }
    public String getCodigo() { return codigo; }
    public String getNombre() { return nombre; }
    public String getUnidad() { return unidad; }
}
