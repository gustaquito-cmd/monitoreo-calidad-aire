package com.monitoreo.aire.importaciones;

import static org.assertj.core.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "IMPORTACIONES_INTEGRATION_TEST", matches = "true")
class ImportacionPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ImportacionService service;
    String sufijo;
    int usuario;

    @BeforeEach
    void preparar() {
        sufijo = UUID.randomUUID().toString().substring(0, 8);
        usuario = jdbc.queryForObject("""
                INSERT INTO usuario (nombre,email,password,rol_id)
                VALUES ('Prueba CSV', ?, 'solo-prueba', (SELECT id FROM rol WHERE nombre='TECNICO'))
                RETURNING id
                """, Integer.class, "csv-" + sufijo + "@example.test");
    }

    @Test
    void estacionesMixtasPersistenSoloTresYAdmitenBomComillasYSaltos() throws Exception {
        String a = "A" + sufijo, b = "B" + sufijo, c = "C" + sufijo, d = "D" + sufijo;
        var resultado = service.estaciones(csv("\uFEFFcodigo,nombre,latitud,longitud,elevacion\r\n"
                + a + ",\"Estación, \"\"uno\"\"\nsegunda línea\",19,-99,100\r\n"
                + b + ",Segunda,-90,180,\r\n" + c + ",Tercera,90,-180,0\r\n"
                + a + ",Duplicada,0,0,\r\n" + d + ",Inválida,91,0,\r\n"));
        assertThat(resultado.totalFilas()).isEqualTo(5);
        assertThat(resultado.importadas()).isEqualTo(3);
        assertThat(resultado.rechazadas()).isEqualTo(2);
        assertThat(resultado.errores()).extracting(ImportacionDtos.ErrorFila::fila).containsExactly(5L, 6L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM estacion WHERE codigo IN (?,?,?,?)", Integer.class, a,b,c,d)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT nombre FROM estacion WHERE codigo=?", String.class, a))
                .isEqualTo("Estación, \"uno\"\nsegunda línea");
        var existente = service.estaciones(csv("codigo,nombre,latitud,longitud\n" + a + ",Otro,0,0\n"));
        assertThat(existente.importadas()).isZero();
        assertThat(existente.errores().get(0).campo()).isEqualTo("codigo");
    }

    @Test
    void medicionesMixtasValidanYGuardanUtc() throws Exception {
        String codigo = "M" + sufijo;
        int estacion = jdbc.queryForObject("""
                INSERT INTO estacion (codigo,nombre,ubicacion)
                VALUES (?, 'Prueba CSV', ST_SetSRID(ST_MakePoint(-99,19),4326)) RETURNING id
                """, Integer.class, codigo);
        String cabecera = "estacion_codigo,contaminante_codigo,valor,fecha_hora\n";
        var resultado = service.mediciones(csv(cabecera
                + codigo + ",PM2_5,1,2025-01-01T10:00:00+02:00\n"
                + codigo + ",PM2_5,2,2025-01-01T09:00:00Z\n"
                + codigo + ",PM10,3,2025-01-01T10:00:00Z\n"
                + "NO_EXISTE,PM2_5,4,2025-01-01T10:00:00Z\n"
                + codigo + ",NO_EXISTE,5,2025-01-01T10:00:00Z\n"), usuario);
        assertThat(resultado.totalFilas()).isEqualTo(5);
        assertThat(resultado.importadas()).isEqualTo(3);
        assertThat(resultado.rechazadas()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM medicion WHERE estacion_id=?", Integer.class, estacion)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT fecha_hora::text FROM medicion WHERE estacion_id=? AND valor=1", String.class, estacion))
                .isEqualTo("2025-01-01 08:00:00");
        var invalidas = service.mediciones(csv(cabecera + codigo + ",PM2_5,NaN,2025-01-01T00:00:00Z\n"
                + codigo + ",PM2_5,Infinity,2025-01-01T00:00:00Z\n"
                + codigo + ",PM2_5,no-numero,fecha-mal\n"
                + codigo + ",PM2_5,,2099-01-01T00:00:00Z\n"), usuario);
        assertThat(invalidas.importadas()).isZero();
        assertThat(invalidas.rechazadas()).isEqualTo(4);
        assertThat(invalidas.errores()).extracting(ImportacionDtos.ErrorFila::campo).contains("valor", "fecha_hora");
    }

    @Test
    void rechazaErroresEstructuralesYLimitesAntesDeImportar() throws Exception {
        String cabecera = "codigo,nombre,latitud,longitud\n";
        assertThatThrownBy(() -> service.estaciones(csv(""))).isInstanceOf(ImportacionArchivoException.class);
        assertThatThrownBy(() -> service.estaciones(csv("codigo,nombre\nx,y\n"))).isInstanceOf(ImportacionArchivoException.class);
        assertThatThrownBy(() -> service.mediciones(csv("estacion_codigo,valor\nx,1\n"), usuario)).isInstanceOf(ImportacionArchivoException.class);
        assertThatThrownBy(() -> service.mediciones(csv(""), usuario)).isInstanceOf(ImportacionArchivoException.class);
        assertThatThrownBy(() -> service.estaciones(csv(cabecera + "X" + sufijo + ",Nombre,0,0\n\"sin cerrar"))).isInstanceOf(ImportacionArchivoException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM estacion WHERE codigo=?", Integer.class, "X" + sufijo)).isZero();
        assertThatThrownBy(() -> service.estaciones(csv(cabecera + ("x,n,0,0\n".repeat(10001))))).hasMessageContaining("10.000");
        assertThatThrownBy(() -> service.mediciones(csv("estacion_codigo,contaminante_codigo,valor,fecha_hora\n"
                + "x,x,1,2025-01-01T00:00:00Z\n".repeat(10001)), usuario)).hasMessageContaining("10.000");
        assertThatThrownBy(() -> service.estaciones(new MockMultipartFile("archivo", "../datos.csv", "text/csv", "x".getBytes())))
                .isInstanceOf(ImportacionArchivoException.class);
        assertThatThrownBy(() -> service.estaciones(new MockMultipartFile("archivo", "datos.csv", "text/csv", new byte[] {(byte) 0xff})))
                .hasMessageContaining("UTF-8");
        assertThatThrownBy(() -> service.estaciones(new MockMultipartFile("archivo", "datos.csv", "text/csv", new byte[512 * 1024 + 1])))
                .hasMessageContaining("512 KiB");
        assertThatThrownBy(() -> service.estaciones(new MockMultipartFile("archivo", "datos.txt", "text/csv", cabecera.getBytes(StandardCharsets.UTF_8))))
                .hasMessageContaining("CSV");
    }

    @Test
    void admiteExactamenteDiezMilFilasYRechazaEstacionesInactivas() throws Exception {
        String codigo = "I" + sufijo;
        jdbc.update("""
                INSERT INTO estacion (codigo,nombre,ubicacion,activa)
                VALUES (?, 'Inactiva CSV', ST_SetSRID(ST_MakePoint(-99,19),4326), false)
                """, codigo);
        var mediciones = service.mediciones(csv("estacion_codigo,contaminante_codigo,valor,fecha_hora\n"
                + (codigo + ",PM2_5,1,2025-01-01T00:00:00Z\n").repeat(10000)), usuario);
        assertThat(mediciones.totalFilas()).isEqualTo(10000);
        assertThat(mediciones.importadas()).isZero();
        assertThat(mediciones.rechazadas()).isEqualTo(10000);
        assertThat(mediciones.errores().get(0).mensaje()).contains("inactiva");
        var estaciones = service.estaciones(csv("codigo,nombre,latitud,longitud\n"
                + (codigo + ",Nombre,0,0\n").repeat(10000)));
        assertThat(estaciones.totalFilas()).isEqualTo(10000);
        assertThat(estaciones.importadas()).isZero();
        assertThat(estaciones.rechazadas()).isEqualTo(10000);
    }

    @Test
    void validaObligatoriosYLimiteExactoDeBytes() throws Exception {
        String cabecera = "codigo,nombre,latitud,longitud\n";
        var obligatorios = service.estaciones(csv(cabecera + ",,no-numero,181\n"));
        assertThat(obligatorios.rechazadas()).isEqualTo(1);
        assertThat(obligatorios.errores()).extracting(ImportacionDtos.ErrorFila::campo)
                .containsExactlyInAnyOrder("codigo", "nombre", "latitud", "longitud");
        String inicio = cabecera + "L" + sufijo + ",";
        String fin = ",0,0\n";
        String contenido = inicio + "x".repeat(512 * 1024 - inicio.length() - fin.length()) + fin;
        assertThat(contenido.getBytes(StandardCharsets.UTF_8)).hasSize(512 * 1024);
        var limite = service.estaciones(csv(contenido));
        assertThat(limite.totalFilas()).isEqualTo(1);
        assertThat(limite.rechazadas()).isEqualTo(1);
        assertThat(limite.errores()).extracting(ImportacionDtos.ErrorFila::campo).contains("nombre");
    }

    private MockMultipartFile csv(String contenido) {
        return new MockMultipartFile("archivo", "datos.csv", "text/csv", contenido.getBytes(StandardCharsets.UTF_8));
    }
}
