package com.monitoreo.aire.umbrales;

import java.util.List;
import com.monitoreo.aire.umbrales.UmbralDtos.Clasificacion;
import com.monitoreo.aire.umbrales.UmbralDtos.Request;
import com.monitoreo.aire.umbrales.UmbralDtos.Response;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UmbralService {
    private final JdbcTemplate jdbc;

    public UmbralService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional(readOnly = true)
    public List<Response> listar(Integer contaminanteId) {
        if (contaminanteId != null && contaminanteId <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String sql = "SELECT id, contaminante_id, nivel, valor_desde, valor_hasta, color_hex FROM umbral_contaminacion";
        if (contaminanteId != null) sql += " WHERE contaminante_id = ?";
        sql += " ORDER BY contaminante_id, valor_desde, id";
        return jdbc.query(sql, (rs, row) -> new Response(rs.getInt("id"), rs.getInt("contaminante_id"),
                        rs.getString("nivel"), rs.getDouble("valor_desde"),
                        rs.getObject("valor_hasta", Double.class), rs.getString("color_hex")),
                contaminanteId == null ? new Object[] {} : new Object[] { contaminanteId });
    }

    @Transactional(readOnly = true)
    public Response consultar(int id) { return buscar(id, false); }

    @Transactional
    public Response crear(Request request) {
        validar(request);
        bloquearContaminante(request.contaminanteId());
        comprobarSolapamiento(request, 0);
        Integer id = jdbc.queryForObject("""
                INSERT INTO umbral_contaminacion (contaminante_id,nivel,valor_desde,valor_hasta,color_hex)
                VALUES (?,?,?,?,?) RETURNING id
                """, Integer.class, request.contaminanteId(), request.nivel().trim(), request.valorDesde(),
                request.valorHasta(), request.colorHex());
        return buscar(id, false);
    }

    @Transactional
    public Response editar(int id, Request request) {
        validar(request);
        Response anterior = buscar(id, true);
        int primero = Math.min(anterior.contaminanteId(), request.contaminanteId());
        int segundo = Math.max(anterior.contaminanteId(), request.contaminanteId());
        bloquearContaminante(primero);
        if (primero != segundo) bloquearContaminante(segundo);
        comprobarSolapamiento(request, id);
        jdbc.update("""
                UPDATE umbral_contaminacion SET contaminante_id=?, nivel=?, valor_desde=?, valor_hasta=?, color_hex=?
                WHERE id=?
                """, request.contaminanteId(), request.nivel().trim(), request.valorDesde(), request.valorHasta(),
                request.colorHex(), id);
        return buscar(id, false);
    }

    @Transactional
    public Response eliminar(int id) {
        Response anterior = buscar(id, true);
        bloquearContaminante(anterior.contaminanteId());
        jdbc.update("DELETE FROM umbral_contaminacion WHERE id=?", id);
        return anterior;
    }

    public Clasificacion clasificar(int contaminanteId, double valor, List<Response> umbrales) {
        return umbrales.stream()
                .filter(u -> u.contaminanteId() == contaminanteId && valor >= u.valorDesde()
                        && (u.valorHasta() == null || valor < u.valorHasta()))
                .findFirst().map(u -> new Clasificacion(u.nivel(), u.colorHex()))
                .orElse(new Clasificacion("Sin clasificación", null));
    }

    private void validar(Request request) {
        if (!Double.isFinite(request.valorDesde()) || (request.valorHasta() != null
                && (!Double.isFinite(request.valorHasta()) || request.valorHasta() <= request.valorDesde()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }

    private Response buscar(int id, boolean bloquear) {
        List<Response> resultados = jdbc.query("""
                SELECT id, contaminante_id, nivel, valor_desde, valor_hasta, color_hex
                FROM umbral_contaminacion WHERE id=?
                """ + (bloquear ? " FOR UPDATE" : ""), (rs, row) ->
                new Response(rs.getInt("id"), rs.getInt("contaminante_id"), rs.getString("nivel"),
                        rs.getDouble("valor_desde"), rs.getObject("valor_hasta", Double.class),
                        rs.getString("color_hex")), id);
        return resultados.stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void bloquearContaminante(int id) {
        if (jdbc.query("SELECT id FROM contaminante WHERE id=? FOR UPDATE", (rs, row) -> rs.getInt(1), id).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private void comprobarSolapamiento(Request request, int id) {
        String sql = """
                SELECT count(*) FROM umbral_contaminacion
                WHERE contaminante_id=? AND id<>? AND (valor_hasta IS NULL OR valor_hasta>?)
                """ + (request.valorHasta() == null ? "" : " AND valor_desde<?");
        Object[] args = request.valorHasta() == null
                ? new Object[] { request.contaminanteId(), id, request.valorDesde() }
                : new Object[] { request.contaminanteId(), id, request.valorDesde(), request.valorHasta() };
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        if (count != null && count > 0) throw new UmbralConflictoException();
    }
}
