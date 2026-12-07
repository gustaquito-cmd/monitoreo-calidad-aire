package com.monitoreo.aire.seguridad;

import com.monitoreo.aire.seguridad.AuthDtos.ErrorResponse;
import com.monitoreo.aire.estaciones.CodigoDuplicadoException;
import com.monitoreo.aire.umbrales.UmbralConflictoException;
import com.monitoreo.aire.analisis.LimiteAnalisisException;
import com.monitoreo.aire.zonas.ZonaEnUsoException;
import com.monitoreo.aire.reportes.LimiteCsvException;
import com.monitoreo.aire.importaciones.ImportacionArchivoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

@RestControllerAdvice
public class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class})
    ResponseEntity<ErrorResponse> badRequest(Exception ex) {
        return response(HttpStatus.BAD_REQUEST, "Datos inválidos");
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorResponse> notFound(NoResourceFoundException ex) {
        return response(HttpStatus.NOT_FOUND, "No encontrado");
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ErrorResponse> forbidden(AccessDeniedException ex) {
        return response(HttpStatus.FORBIDDEN, "Acceso denegado");
    }

    @ExceptionHandler(CodigoDuplicadoException.class)
    ResponseEntity<ErrorResponse> codigoDuplicado(CodigoDuplicadoException ex) {
        return response(HttpStatus.CONFLICT, "El código de estación ya existe");
    }

    @ExceptionHandler(UmbralConflictoException.class)
    ResponseEntity<ErrorResponse> umbralSolapado(UmbralConflictoException ex) {
        return response(HttpStatus.CONFLICT, "El rango se solapa con otro umbral");
    }

    @ExceptionHandler(ZonaEnUsoException.class)
    ResponseEntity<ErrorResponse> zonaEnUso(ZonaEnUsoException ex) {
        return response(HttpStatus.CONFLICT, "La zona tiene estaciones o capas de terreno asociadas");
    }

    @ExceptionHandler(LimiteAnalisisException.class)
    ResponseEntity<ErrorResponse> limiteAnalisis(LimiteAnalisisException ex) {
        return response(HttpStatus.BAD_REQUEST, "Más de 5000 mediciones; restringe el rango de fechas");
    }

    @ExceptionHandler(LimiteCsvException.class)
    ResponseEntity<ErrorResponse> limiteCsv(LimiteCsvException ex) {
        return response(HttpStatus.BAD_REQUEST, "El reporte excede el límite máximo de exportación; reduzca el rango de fechas o seleccione una estación.");
    }

    @ExceptionHandler(ImportacionArchivoException.class)
    ResponseEntity<ErrorResponse> importacionInvalida(ImportacionArchivoException ex) {
        return response(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorResponse> archivoGrande(MaxUploadSizeExceededException ex) {
        return response(HttpStatus.PAYLOAD_TOO_LARGE, "El archivo supera el límite de 512 KiB");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ErrorResponse> status(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        if (status == HttpStatus.CONFLICT) return response(status, "El correo ya está registrado");
        if (status == HttpStatus.BAD_REQUEST) return response(status, "Datos inválidos");
        if (status == HttpStatus.UNAUTHORIZED) return response(status, "No autenticado");
        if (status == HttpStatus.FORBIDDEN) return response(status, "Acceso denegado");
        if (status == HttpStatus.NOT_FOUND) return response(status, "No encontrado");
        if (status == HttpStatus.UNPROCESSABLE_ENTITY) return response(status, ex.getReason());
        log.error("Error interno de la API", ex);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception ex) {
        log.error("Error interno de la API", ex);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno");
    }

    private ResponseEntity<ErrorResponse> response(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(status.value(), message));
    }
}
