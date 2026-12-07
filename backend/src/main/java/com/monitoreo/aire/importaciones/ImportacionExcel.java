package com.monitoreo.aire.importaciones;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipInputStream;
import com.monitoreo.aire.importaciones.ImportacionDtos.ErrorFila;
import org.apache.poi.ooxml.POIXMLException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
class ImportacionExcel {
    private static final int MAX_DESCOMPRIMIDO = 16 * 1024 * 1024;
    private static final int MAX_ENTRADAS_ZIP = 512;

    List<ImportacionFila> leer(MultipartFile archivo, Set<String> requeridas, Set<String> opcionales) throws IOException {
        byte[] bytes = ImportacionArchivos.leer(archivo, Set.of(".xlsx"));
        validarZip(bytes);
        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            if (!"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"
                    .equals(libro.getPackagePart().getContentType()))
                throw new ImportacionArchivoException("Solo se admiten libros XLSX sin macros");
            if (libro.getNumberOfSheets() == 0) throw new ImportacionArchivoException("El XLSX no contiene hojas");
            var hoja = libro.getSheetAt(0);
            Row primera = hoja.getRow(0);
            if (primera == null) throw new ImportacionArchivoException("Falta la cabecera del XLSX");
            Map<Integer, String> columnas = new HashMap<>();
            Set<String> cabeceras = new HashSet<>();
            Set<String> permitidas = new HashSet<>(requeridas);
            permitidas.addAll(opcionales);
            for (Cell celda : primera) {
                if (celda.getCellType() == CellType.BLANK) continue;
                if (celda.getCellType() != CellType.STRING)
                    throw new ImportacionArchivoException("Cabecera XLSX inválida");
                String valor = celda.getStringCellValue().trim();
                if (valor.isEmpty()) continue;
                if (!permitidas.contains(valor) || !cabeceras.add(valor))
                    throw new ImportacionArchivoException("Cabecera XLSX inválida");
                columnas.put(celda.getColumnIndex(), valor);
            }
            if (!cabeceras.containsAll(requeridas))
                throw new ImportacionArchivoException("Faltan columnas obligatorias en el XLSX");
            List<ImportacionFila> filas = new ArrayList<>();
            for (Row fila : hoja) {
                if (fila.getRowNum() == 0 || vacia(fila)) continue;
                if (filas.size() == ImportacionService.MAX_FILAS)
                    throw new ImportacionArchivoException("El archivo supera el límite de 10.000 filas");
                long numero = fila.getRowNum() + 1L;
                Map<String, String> valores = new HashMap<>();
                List<ErrorFila> errores = new ArrayList<>();
                for (String columna : cabeceras) valores.put(columna, "");
                for (Cell celda : fila) {
                    if (celda.getCellType() == CellType.BLANK) continue;
                    String campo = columnas.get(celda.getColumnIndex());
                    if (campo == null) {
                        if (!vacia(celda)) errores.add(new ErrorFila(numero, "fila", "Hay datos fuera de las columnas de la cabecera"));
                        continue;
                    }
                    switch (celda.getCellType()) {
                        case STRING -> valores.put(campo, celda.getStringCellValue());
                        case NUMERIC -> {
                            double valor = celda.getNumericCellValue();
                            if ("fecha_hora".equals(campo) && DateUtil.isCellDateFormatted(celda) && DateUtil.isValidExcelDate(valor)) {
                                try {
                                    valores.put(campo, celda.getLocalDateTimeCellValue().toInstant(ZoneOffset.UTC).toString());
                                } catch (DateTimeException | ArithmeticException ex) {
                                    errores.add(new ErrorFila(numero, campo, "Fecha Excel inválida"));
                                }
                            } else if (Double.isFinite(valor)) {
                                valores.put(campo, BigDecimal.valueOf(valor).stripTrailingZeros().toPlainString());
                            } else {
                                errores.add(new ErrorFila(numero, campo, "Debe ser un número finito"));
                            }
                        }
                        case FORMULA -> errores.add(new ErrorFila(numero, campo, "No se admiten fórmulas"));
                        default -> errores.add(new ErrorFila(numero, campo, "Tipo de celda no admitido"));
                    }
                }
                filas.add(new ImportacionFila(numero, valores, errores));
            }
            if (filas.isEmpty()) throw new ImportacionArchivoException("El XLSX no contiene filas de datos");
            return filas;
        } catch (POIXMLException | IllegalArgumentException ex) {
            throw new ImportacionArchivoException("Archivo XLSX inválido");
        } catch (IOException ex) {
            throw new ImportacionArchivoException("Archivo XLSX inválido");
        }
    }

    private boolean vacia(Row fila) {
        for (Cell celda : fila) if (!vacia(celda)) return false;
        return true;
    }

    private boolean vacia(Cell celda) {
        return celda.getCellType() == CellType.BLANK
                || (celda.getCellType() == CellType.STRING && celda.getStringCellValue().isBlank());
    }

    private void validarZip(byte[] bytes) {
        if (bytes.length < 4 || bytes[0] != 'P' || bytes[1] != 'K' || bytes[2] != 3 || bytes[3] != 4)
            throw new ImportacionArchivoException("Archivo XLSX inválido");
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            byte[] buffer = new byte[8192];
            long total = 0;
            int entradas = 0;
            while (zip.getNextEntry() != null) {
                if (++entradas > MAX_ENTRADAS_ZIP) throw new ImportacionArchivoException("El XLSX contiene demasiadas entradas");
                int n;
                while ((n = zip.read(buffer)) != -1) {
                    total += n;
                    if (total > MAX_DESCOMPRIMIDO) throw new ImportacionArchivoException("El XLSX descomprimido supera 16 MiB");
                }
            }
        } catch (IOException ex) {
            throw new ImportacionArchivoException("Archivo XLSX inválido");
        }
    }
}
