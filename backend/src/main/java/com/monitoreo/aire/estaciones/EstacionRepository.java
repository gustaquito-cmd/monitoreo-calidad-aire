package com.monitoreo.aire.estaciones;

import org.springframework.data.jpa.repository.JpaRepository;

public interface EstacionRepository extends JpaRepository<Estacion, Integer> {
    boolean existsByCodigoAndIdNot(String codigo, Integer id);
    boolean existsByCodigo(String codigo);
}
