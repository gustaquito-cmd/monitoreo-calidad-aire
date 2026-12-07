package com.monitoreo.aire.meteorologia;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ObservacionMeteorologicaRepository
        extends JpaRepository<ObservacionMeteorologica, Long>, JpaSpecificationExecutor<ObservacionMeteorologica> {}
