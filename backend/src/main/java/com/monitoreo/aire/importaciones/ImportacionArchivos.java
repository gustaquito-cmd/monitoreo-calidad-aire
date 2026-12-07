package com.monitoreo.aire.importaciones;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import org.springframework.web.multipart.MultipartFile;

final class ImportacionArchivos {
    private ImportacionArchivos() {}

    static byte[] leer(MultipartFile archivo, Set<String> extensiones) throws IOException {
        String nombre = archivo.getOriginalFilename();
        if (nombre == null || nombre.contains("/") || nombre.contains("\\") || nombre.contains(":")
                || extensiones.stream().noneMatch(ext -> nombre.toLowerCase(Locale.ROOT).endsWith(ext))) {
            throw new ImportacionArchivoException("Extensión de archivo inválida");
        }
        if (archivo.isEmpty()) throw new ImportacionArchivoException("El archivo está vacío");
        if (archivo.getSize() > ImportacionService.MAX_BYTES)
            throw new ImportacionArchivoException("El archivo supera el límite de 512 KiB");
        byte[] bytes = archivo.getBytes();
        if (bytes.length > ImportacionService.MAX_BYTES)
            throw new ImportacionArchivoException("El archivo supera el límite de 512 KiB");
        return bytes;
    }

    static String utf8(byte[] bytes) {
        try {
            String texto = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            return texto.startsWith("\uFEFF") ? texto.substring(1) : texto;
        } catch (CharacterCodingException ex) {
            throw new ImportacionArchivoException("El archivo debe estar codificado en UTF-8");
        }
    }
}
