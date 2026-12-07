package com.monitoreo.aire.mediciones;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface MedicionRepository extends JpaRepository<Medicion, Long>, JpaSpecificationExecutor<Medicion> {}
