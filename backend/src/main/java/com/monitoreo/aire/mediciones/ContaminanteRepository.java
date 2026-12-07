package com.monitoreo.aire.mediciones;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ContaminanteRepository extends JpaRepository<Contaminante, Integer> {
    Optional<Contaminante> findByCodigo(String codigo);
}
