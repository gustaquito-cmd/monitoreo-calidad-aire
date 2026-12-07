package com.monitoreo.aire.importaciones;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import com.monitoreo.aire.estaciones.Estacion;
import com.monitoreo.aire.estaciones.EstacionDtos;
import com.monitoreo.aire.estaciones.EstacionRepository;
import com.monitoreo.aire.estaciones.EstacionService;
import com.monitoreo.aire.importaciones.ImportacionDtos.ErrorFila;
import com.monitoreo.aire.importaciones.ImportacionDtos.Resultado;
import com.monitoreo.aire.mediciones.Contaminante;
import com.monitoreo.aire.mediciones.ContaminanteRepository;
import com.monitoreo.aire.mediciones.MedicionDtos;
import com.monitoreo.aire.mediciones.MedicionService;
import com.monitoreo.aire.tiempo.FechasUtc;
import jakarta.validation.Validator;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ImportacionService {
    public static final int MAX_FILAS = 10000;
    public static final int MAX_BYTES = 512 * 1024;
    private final EstacionService estacionesService;
    private final MedicionService medicionesService;
    private final EstacionRepository estaciones;
    private final ContaminanteRepository contaminantes;
    private final Validator validator;
    private final ImportacionExcel excel;

    public ImportacionService(EstacionService estacionesService, MedicionService medicionesService,
                              EstacionRepository estaciones, ContaminanteRepository contaminantes, Validator validator,
                              ImportacionExcel excel) {
        this.estacionesService = estacionesService;
        this.medicionesService = medicionesService;
        this.estaciones = estaciones;
        this.contaminantes = contaminantes;
        this.validator = validator;
        this.excel = excel;
    }

    @Transactional
    public Resultado estaciones(MultipartFile archivo) throws IOException {
        return procesarEstaciones(leer(archivo, Set.of("codigo", "nombre", "latitud", "longitud"), Set.of("elevacion")));
    }

    @Transactional
    public Resultado estacionesExcel(MultipartFile archivo) throws IOException {
        return procesarEstaciones(excel.leer(archivo, Set.of("codigo", "nombre", "latitud", "longitud"), Set.of("elevacion")));
    }

    private Resultado procesarEstaciones(List<ImportacionFila> registros) {
        List<ErrorFila> errores = new ArrayList<>();
        List<EstacionDtos.Request> validas = new ArrayList<>();
        Set<String> codigos = new HashSet<>();
        Map<String, Boolean> codigosExistentes = new HashMap<>();
        for (int i = 0; i < registros.size(); i++) {
            ImportacionFila fila = registros.get(i);
            long numero = fila.numero();
            int antes = errores.size();
            errores.addAll(fila.errores());
            String codigo = fila.get("codigo").trim(), nombre = fila.get("nombre").trim();
            Double latitud = numero(fila.get("latitud"), numero, "latitud", true, errores);
            Double longitud = numero(fila.get("longitud"), numero, "longitud", true, errores);
            Double elevacion = fila.isMapped("elevacion") ? numero(fila.get("elevacion"), numero, "elevacion", false, errores) : null;
            var request = new EstacionDtos.Request(codigo, nombre, null, latitud, longitud, elevacion, null);
            validator.validate(request).stream().sorted((a, b) -> a.getPropertyPath().toString().compareTo(b.getPropertyPath().toString()))
                    .filter(v -> !((v.getPropertyPath().toString().equals("latitud") && latitud == null)
                            || (v.getPropertyPath().toString().equals("longitud") && longitud == null)))
                    .forEach(v -> {
                        String campo = v.getPropertyPath().toString();
                        String mensaje = switch (campo) {
                            case "latitud" -> "La latitud debe estar entre -90 y 90";
                            case "longitud" -> "La longitud debe estar entre -180 y 180";
                            case "codigo" -> "El código es obligatorio y admite hasta 30 caracteres";
                            case "nombre" -> "El nombre es obligatorio y admite hasta 150 caracteres";
                            default -> "Valor inválido";
                        };
                        errores.add(new ErrorFila(numero, campo, mensaje));
                    });
            if (!codigo.isBlank() && (codigos.contains(codigo)
                    || codigosExistentes.computeIfAbsent(codigo, estaciones::existsByCodigo))) {
                errores.add(new ErrorFila(numero, "codigo", "El código de estación ya existe"));
            }
            if (errores.size() == antes) { codigos.add(codigo); validas.add(request); }
        }
        for (var request : validas) estacionesService.crear(request);
        return resultado(registros.size(), validas.size(), errores);
    }

    @Transactional
    public Resultado mediciones(MultipartFile archivo, int usuarioId) throws IOException {
        return procesarMediciones(leer(archivo, Set.of("estacion_codigo", "contaminante_codigo", "valor", "fecha_hora"), Set.of()), usuarioId);
    }

    @Transactional
    public Resultado medicionesExcel(MultipartFile archivo, int usuarioId) throws IOException {
        return procesarMediciones(excel.leer(archivo, Set.of("estacion_codigo", "contaminante_codigo", "valor", "fecha_hora"), Set.of()), usuarioId);
    }

    private Resultado procesarMediciones(List<ImportacionFila> registros, int usuarioId) {
        List<ErrorFila> errores = new ArrayList<>();
        List<MedicionDtos.Request> validas = new ArrayList<>();
        Map<String, Optional<Estacion>> estacionesCache = new HashMap<>();
        Map<String, Optional<Contaminante>> contaminantesCache = new HashMap<>();
        for (int i = 0; i < registros.size(); i++) {
            ImportacionFila fila = registros.get(i);
            long numero = fila.numero();
            int antes = errores.size();
            errores.addAll(fila.errores());
            String estacionCodigo = fila.get("estacion_codigo").trim();
            String contaminanteCodigo = fila.get("contaminante_codigo").trim();
            Optional<Estacion> estacion = estacionesCache.computeIfAbsent(estacionCodigo, estaciones::findByCodigo);
            Optional<Contaminante> contaminante = contaminantesCache.computeIfAbsent(contaminanteCodigo, contaminantes::findByCodigo);
            if (estacion.isEmpty()) errores.add(new ErrorFila(numero, "estacion_codigo", "Estación inexistente"));
            else if (!estacion.get().isActiva()) errores.add(new ErrorFila(numero, "estacion_codigo", "La estación está inactiva"));
            if (contaminante.isEmpty()) errores.add(new ErrorFila(numero, "contaminante_codigo", "Contaminante inexistente"));
            Double valor = numero(fila.get("valor"), numero, "valor", true, errores);
            Instant fecha = fecha(fila.get("fecha_hora"), numero, errores);
            if (errores.size() == antes) {
                var request = new MedicionDtos.Request(estacion.orElseThrow().getId(), contaminante.orElseThrow().getId(), valor, fecha);
                validator.validate(request).forEach(v -> errores.add(new ErrorFila(numero, v.getPropertyPath().toString(), "Valor inválido")));
                if (errores.size() == antes) validas.add(request);
            }
        }
        for (var request : validas) medicionesService.crear(request, usuarioId);
        return resultado(registros.size(), validas.size(), errores);
    }

    private Resultado resultado(int total, int importadas, List<ErrorFila> errores) {
        return new Resultado(total, importadas, total - importadas, List.copyOf(errores));
    }

    private Double numero(String texto, long fila, String campo, boolean requerido, List<ErrorFila> errores) {
        String valor = texto.trim();
        if (valor.isEmpty() && !requerido) return null;
        try {
            double numero = Double.parseDouble(valor);
            if (Double.isFinite(numero)) return numero;
        } catch (NumberFormatException ex) {
            errores.add(new ErrorFila(fila, campo, "Debe ser un número finito"));
            return null;
        }
        errores.add(new ErrorFila(fila, campo, "Debe ser un número finito"));
        return null;
    }

    private Instant fecha(String texto, long fila, List<ErrorFila> errores) {
        try {
            Instant fecha = FechasUtc.parse(texto.trim());
            if (!FechasUtc.fueraDeTolerancia(fecha)) return fecha;
        } catch (ResponseStatusException ex) {
            errores.add(new ErrorFila(fila, "fecha_hora", "Fecha UTC inválida o demasiado futura"));
            return null;
        }
        errores.add(new ErrorFila(fila, "fecha_hora", "Fecha UTC inválida o demasiado futura"));
        return null;
    }

    private List<ImportacionFila> leer(MultipartFile archivo, Set<String> requeridas, Set<String> opcionales) throws IOException {
        String nombre = archivo.getOriginalFilename();
        if (nombre == null || nombre.contains("/") || nombre.contains("\\") || nombre.contains(":")
                || !nombre.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new ImportacionArchivoException("Seleccione un archivo CSV válido");
        }
        if (archivo.isEmpty()) throw new ImportacionArchivoException("El archivo CSV está vacío");
        if (archivo.getSize() > MAX_BYTES) throw new ImportacionArchivoException("El archivo supera el límite de 512 KiB");
        String texto;
        try {
            texto = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(archivo.getBytes())).toString();
        } catch (CharacterCodingException ex) {
            throw new ImportacionArchivoException("El archivo debe estar codificado en UTF-8");
        }
        if (texto.startsWith("\uFEFF")) texto = texto.substring(1);
        if (texto.chars().anyMatch(c -> c < 32 && c != '\n' && c != '\r' && c != '\t'))
            throw new ImportacionArchivoException("El archivo contiene caracteres no válidos");
        CSVFormat formato = CSVFormat.RFC4180.builder().setHeader().setSkipHeaderRecord(true).build();
        try (CSVParser parser = CSVParser.parse(texto, formato)) {
            List<String> cabeceras = parser.getHeaderNames();
            Set<String> permitidas = new HashSet<>(requeridas);
            permitidas.addAll(opcionales);
            if (!cabeceras.containsAll(requeridas) || cabeceras.size() != new HashSet<>(cabeceras).size()
                    || !permitidas.containsAll(cabeceras)) {
                throw new ImportacionArchivoException("Cabecera CSV inválida o columnas obligatorias faltantes");
            }
            List<ImportacionFila> registros = new ArrayList<>();
            for (CSVRecord fila : parser) {
                if (!fila.isConsistent()) throw new ImportacionArchivoException("Cantidad de columnas incorrecta en el CSV");
                Map<String, String> valores = new HashMap<>();
                for (String cabecera : cabeceras) valores.put(cabecera, fila.get(cabecera));
                registros.add(new ImportacionFila(registros.size() + 2L, valores, List.of()));
                if (registros.size() > MAX_FILAS) throw new ImportacionArchivoException("El archivo supera el límite de 10.000 filas");
            }
            if (registros.isEmpty()) throw new ImportacionArchivoException("El archivo CSV no contiene filas de datos");
            return registros;
        } catch (IOException | UncheckedIOException | IllegalArgumentException ex) {
            throw new ImportacionArchivoException("Estructura CSV inválida");
        }
    }
}
