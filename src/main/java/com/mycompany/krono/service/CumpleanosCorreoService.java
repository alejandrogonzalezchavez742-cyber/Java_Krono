package com.mycompany.krono.service;

import com.mycompany.krono.dao.CumpleanosDAO;
import com.mycompany.krono.model.Cumpleanos;
import com.mycompany.krono.util.Fechas;
import com.mycompany.krono.util.Preferencias;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Correo el mismo día de cada cumpleaños, a partir de las {@link #HORA_ENVIO}.
 * Si hay varios cumpleaños el mismo día, van juntos en un solo correo.
 *
 * Los ya enviados se guardan en krono.properties como {@code fecha:id,id} para no repetirlos
 * aunque se reinicie Krono. Un cumpleaños agregado más tarde ese mismo día se envía aparte.
 */
public class CumpleanosCorreoService {

    private static final LocalTime HORA_ENVIO = LocalTime.of(9, 0);
    private static final String CLAVE_ENVIADOS = "correo.cumpleanosEnviados";
    private static final int MINUTOS_REINTENTO = 15;

    private final CumpleanosDAO cumpleanosDAO = new CumpleanosDAO();
    private final CorreoService correo = new CorreoService();
    private LocalDateTime noAntesDe = LocalDateTime.MIN;

    /** Llamado periódicamente por {@link AlarmaService}: envía los cumpleaños de hoy que falten. */
    public void revisar(LocalDateTime ahora) {
        if (ahora.isBefore(noAntesDe) || ahora.toLocalTime().isBefore(HORA_ENVIO)) {
            return;
        }
        CorreoService.Cuenta cuenta = CorreoService.cuenta();
        if (cuenta == null) {
            return;
        }
        LocalDate hoy = ahora.toLocalDate();
        try {
            Set<Long> enviados = enviadosDe(hoy);
            List<Cumpleanos> pendientes = new ArrayList<>();
            for (Cumpleanos c : cumpleanosDAO.listarTodos()) {
                if (hoy.equals(c.ocurrenciaEn(hoy.getYear())) && !enviados.contains(c.getId())) {
                    pendientes.add(c);
                }
            }
            if (pendientes.isEmpty()) {
                return;
            }
            correo.enviarHtml(cuenta, asunto(pendientes), html(pendientes, hoy));
            pendientes.forEach(c -> enviados.add(c.getId()));
            Preferencias.set(CLAVE_ENVIADOS, hoy + ":" + enviados.stream()
                    .map(String::valueOf).collect(Collectors.joining(",")));
        } catch (Exception e) {
            noAntesDe = ahora.plusMinutes(MINUTOS_REINTENTO);
            System.err.println("[Krono] No se pudo enviar el correo de cumpleaños (se reintenta en "
                    + MINUTOS_REINTENTO + " min): " + e.getMessage());
        }
    }

    /** Ids ya enviados hoy; un valor de otro día cuenta como vacío. */
    private static Set<Long> enviadosDe(LocalDate hoy) {
        String valor = Preferencias.get(CLAVE_ENVIADOS, "");
        Set<Long> ids = new LinkedHashSet<>();
        String prefijo = hoy + ":";
        if (valor.startsWith(prefijo)) {
            Arrays.stream(valor.substring(prefijo.length()).split(","))
                    .filter(s -> !s.isBlank())
                    .forEach(s -> ids.add(Long.valueOf(s.trim())));
        }
        return ids;
    }

    private static String asunto(List<Cumpleanos> lista) {
        if (lista.size() == 1) {
            return "🎂 Hoy es el cumpleaños de " + lista.get(0).getNombre();
        }
        return "🎂 Hoy cumplen años: " + lista.stream().map(Cumpleanos::getNombre).collect(Collectors.joining(", "));
    }

    private static String html(List<Cumpleanos> lista, LocalDate hoy) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:600px;color:#1f2937\">");
        sb.append("<h2 style=\"margin:0 0 4px\">🎂 Cumpleaños de hoy</h2>");
        sb.append("<p style=\"margin:0 0 20px;color:#6b7280\">").append(esc(Fechas.largo(hoy))).append("</p>");
        for (Cumpleanos c : lista) {
            Integer edad = c.edadEn(hoy.getYear());
            sb.append("<div style=\"margin:0 0 12px;padding-left:10px;border-left:4px solid #7C4DFF\">");
            sb.append("<div style=\"font-size:15px\"><b>").append(esc(c.getNombre())).append("</b>");
            if (edad != null && edad > 0) {
                sb.append(" · cumple ").append(edad).append(edad == 1 ? " año" : " años");
            }
            sb.append("</div>");
            if (c.getNotas() != null && !c.getNotas().isBlank()) {
                sb.append("<div style=\"font-size:12px;color:#6b7280\">").append(esc(c.getNotas())).append("</div>");
            }
            sb.append("</div>");
        }
        sb.append("<p>¡No olvides felicitar!</p>");
        sb.append("<p style=\"margin-top:28px;font-size:12px;color:#9ca3af\">Enviado por Krono.</p></div>");
        return sb.toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
