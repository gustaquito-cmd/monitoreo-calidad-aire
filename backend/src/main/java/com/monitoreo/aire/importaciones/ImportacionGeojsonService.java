package com.monitoreo.aire.importaciones;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.monitoreo.aire.importaciones.ImportacionDtos.ErrorFila;
import com.monitoreo.aire.importaciones.ImportacionDtos.Resultado;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Geometria;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Request;
import com.monitoreo.aire.zonas.ZonaEstudioRepository;
import com.monitoreo.aire.zonas.ZonaEstudioService;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ImportacionGeojsonService {
    private final ObjectMapper json;
    private final ZonaEstudioService zonasService;
    private final ZonaEstudioRepository zonas;
    private final Validator validator;

    public ImportacionGeojsonService(ObjectMapper json, ZonaEstudioService zonasService,
                                     ZonaEstudioRepository zonas, Validator validator) {
        this.json = json;
        this.zonasService = zonasService;
        this.zonas = zonas;
        this.validator = validator;
    }

    @Transactional
    public Resultado importar(MultipartFile archivo) throws IOException {
        String texto = ImportacionArchivos.utf8(ImportacionArchivos.leer(archivo, Set.of(".geojson", ".json")));
        JsonNode raiz;
        try {
            raiz = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(texto);
        } catch (JsonProcessingException ex) {
            throw new ImportacionArchivoException("GeoJSON inválido");
        }
        if (raiz == null || !raiz.isObject() || raiz.has("crs"))
            throw new ImportacionArchivoException("GeoJSON inválido o sistema de coordenadas no admitido");
        List<JsonNode> features = new ArrayList<>();
        if ("Feature".equals(raiz.path("type").asText())) {
            features.add(raiz);
        } else if ("FeatureCollection".equals(raiz.path("type").asText()) && raiz.path("features").isArray()) {
            for (JsonNode feature : raiz.path("features")) {
                if (features.size() == ImportacionService.MAX_FILAS)
                    throw new ImportacionArchivoException("El archivo supera el límite de 10.000 elementos");
                features.add(feature);
            }
        } else {
            throw new ImportacionArchivoException("Se requiere Feature o FeatureCollection");
        }
        if (features.isEmpty()) throw new ImportacionArchivoException("El GeoJSON no contiene elementos");
        List<ErrorFila> errores = new ArrayList<>();
        List<Request> validas = new ArrayList<>();
        Set<String> nombres = new HashSet<>();
        Map<String, Boolean> existentes = new HashMap<>();
        for (int i = 0; i < features.size(); i++) {
            long numero = i + 1L;
            int antes = errores.size();
            JsonNode feature = features.get(i);
            if (!feature.isObject() || !"Feature".equals(feature.path("type").asText()) || feature.has("crs")) {
                errores.add(new ErrorFila(numero, "feature", "Se requiere un Feature GeoJSON válido sin CRS explícito"));
                continue;
            }
            JsonNode propiedades = feature.path("properties");
            JsonNode nombreNode = propiedades.path("nombre");
            String nombre = nombreNode.isTextual() ? nombreNode.textValue().trim() : "";
            JsonNode descripcionNode = propiedades.path("descripcion");
            String descripcion = null;
            if (!descripcionNode.isMissingNode() && !descripcionNode.isNull()) {
                if (descripcionNode.isTextual()) descripcion = descripcionNode.textValue();
                else errores.add(new ErrorFila(numero, "descripcion", "La descripción debe ser texto"));
            }
            Geometria geometria = geometria(feature.path("geometry"), numero, errores);
            if (nombre.isBlank() || nombre.length() > 150)
                errores.add(new ErrorFila(numero, "nombre", "El nombre es obligatorio y admite hasta 150 caracteres"));
            if (!nombre.isBlank() && (nombres.contains(nombre) || existentes.computeIfAbsent(nombre, zonas::existsByNombre)))
                errores.add(new ErrorFila(numero, "nombre", "Ya existe una zona con este nombre"));
            if (geometria != null) {
                try {
                    zonasService.validarGeometria(geometria);
                } catch (ResponseStatusException ex) {
                    errores.add(new ErrorFila(numero, "geometry", "Polígono inválido o coordenadas fuera de rango"));
                }
            }
            if (errores.size() == antes) {
                Request request = new Request(nombre, descripcion, geometria);
                validator.validate(request).forEach(v -> errores.add(new ErrorFila(numero, v.getPropertyPath().toString(), "Valor inválido")));
                if (errores.size() == antes) { nombres.add(nombre); validas.add(request); }
            }
        }
        for (Request request : validas) zonasService.crear(request);
        return new Resultado(features.size(), validas.size(), features.size() - validas.size(), List.copyOf(errores));
    }

    private Geometria geometria(JsonNode nodo, long numero, List<ErrorFila> errores) {
        if (!nodo.isObject() || nodo.has("crs") || !"Polygon".equals(nodo.path("type").asText())
                || !nodo.path("coordinates").isArray()) {
            errores.add(new ErrorFila(numero, "geometry", "Se requiere geometría Polygon"));
            return null;
        }
        List<List<List<Double>>> anillos = new ArrayList<>();
        for (JsonNode anillo : nodo.path("coordinates")) {
            if (!anillo.isArray()) {
                errores.add(new ErrorFila(numero, "geometry", "Coordenadas inválidas"));
                return null;
            }
            List<List<Double>> puntos = new ArrayList<>();
            for (JsonNode punto : anillo) {
                if (!punto.isArray() || punto.size() != 2 || !punto.get(0).isNumber() || !punto.get(1).isNumber()
                        || !Double.isFinite(punto.get(0).doubleValue()) || !Double.isFinite(punto.get(1).doubleValue())) {
                    errores.add(new ErrorFila(numero, "geometry", "Coordenadas inválidas"));
                    return null;
                }
                puntos.add(List.of(punto.get(0).doubleValue(), punto.get(1).doubleValue()));
            }
            anillos.add(puntos);
        }
        return new Geometria("Polygon", anillos);
    }
}
