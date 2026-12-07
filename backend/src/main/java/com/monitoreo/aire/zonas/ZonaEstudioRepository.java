package com.monitoreo.aire.zonas;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ZonaEstudioRepository extends JpaRepository<ZonaEstudio, Integer> {
    boolean existsByNombre(String nombre);
}
