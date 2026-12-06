package com.mycompany.krono.service;

import com.mycompany.krono.model.CategoriaCalendario;
import com.mycompany.krono.model.Ocurrencia;
import com.mycompany.krono.util.Fechas;
import com.mycompany.krono.util.Preferencias;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

/**
 * Correo de cada domingo con lo que viene en la semana: juntas, tareas, cumpleaños,
 * cortes y fechas límite de pago (lo mismo que muestra el calendario).
 *
 * Se envía el domingo a partir de las {@link #HORA_ENVIO}. Si ese domingo Krono no estuvo abierto,
 * se envía en cuanto se abra durante la semana. La fecha del último envío se guarda en
 * krono.properties para no repetirlo aunque se reinicie Krono.
 */
public class ResumenSemanalService {

    private static final LocalTime HORA_ENVIO = LocalTime.of(9, 0);
    private static final String CLAVE_ULTIMO = "correo.ultimoResumen";
    /** Tras un fallo (sin internet, contraseña mala…) no se reintenta antes de esto. */
    private static final int MINUTOS_REINTENTO = 15;

    private final CalendarioService calendario = new CalendarioService();
    private final CorreoService correo = new CorreoService();
    private LocalDateTime noAntesDe = LocalDateTime.MIN;

    /** Llamado periódicamente por {@link AlarmaService}: envía el resumen si ya toca. */
    public void revisar(LocalDateTime ahora) {
        if (ahora.isBefore(noAntesDe)) {
            return;
        }
        LocalDate domingo = ahora.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        if (ahora.isBefore(domingo.atTime(HORA_ENVIO)) || yaEnviado(domingo)) {
            return;
        }
        CorreoService.Cuenta cuenta = CorreoService.cuenta();
        if (cuenta == null) {
            return;
        }
        try {
            enviar(cuenta, ahora.toLocalDate(), domingo.plusDays(7));
            Preferencias.set(CLAVE_ULTIMO, domingo.toString());
        } catch (Exception e) {
            noAntesDe = ahora.plusMinutes(MINUTOS_REINTENTO);
            System.err.println("[Krono] No se pudo enviar el resumen semanal (se reintenta en "
                    + MINUTOS_REINTENTO + " min): " + e.getMessage());
        }
    }

    /**
     * Envía ya el resumen de hoy al próximo domingo, aunque ya se haya enviado (prueba manual).
     * Cuenta como el resumen de esta semana, para que Krono no lo repita después.
     */
    public void enviarAhora() throws Exception {
        CorreoService.Cuenta cuenta = CorreoService.cuenta();
        if (cuenta == null) {
            throw new IllegalStateException("Falta configurar %USERPROFILE%\\.krono\\correo.properties");
        }
        LocalDate hoy = LocalDate.now();
        enviar(cuenta, hoy, hoy.with(TemporalAdjusters.next(DayOfWeek.SUNDAY)));
        Preferencias.set(CLAVE_ULTIMO, hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY)).toString());
    }

    private static boolean yaEnviado(LocalDate domingo) {
        String ultimo = Preferencias.get(CLAVE_ULTIMO, "");
        return !ultimo.isEmpty() && !LocalDate.parse(ultimo).isBefore(domingo);
    }

    private void enviar(CorreoService.Cuenta cuenta, LocalDate desde, LocalDate hasta) throws Exception {
        Map<LocalDate, List<Ocurrencia>> dias = calendario.cargar(desde, hasta);
        String asunto = "Krono · Lo que viene del " + Fechas.corto(desde) + " al " + Fechas.corto(hasta);
        correo.enviarHtml(cuenta, asunto, html(desde, hasta, dias));
    }

    // ------------------------------------------------------------------- HTML

    static String html(LocalDate desde, LocalDate hasta, Map<LocalDate, List<Ocurrencia>> dias) {
        StringBuilder sb = new StringBuilder();
        sb.append("<div style=\"font-family:Segoe UI,Arial,sans-serif;max-width:600px;color:#1f2937\">");
        sb.append("<h2 style=\"margin:0 0 4px\">Lo que viene esta semana</h2>");
        sb.append("<p style=\"margin:0 0 20px;color:#6b7280\">")
                .append(esc(Fechas.largo(desde))).append(" al ")
                .append(esc(Fechas.largo(hasta).toLowerCase(Fechas.ES))).append("</p>");

        boolean hayAlgo = false;
        for (Map.Entry<LocalDate, List<Ocurrencia>> dia : dias.entrySet()) {
            List<Ocurrencia> pendientes = dia.getValue().stream().filter(o -> !o.completada()).toList();
            if (pendientes.isEmpty()) {
                continue;
            }
            hayAlgo = true;
            sb.append("<h3 style=\"margin:20px 0 8px;font-size:15px;border-bottom:1px solid #e5e7eb;padding-bottom:4px\">")
                    .append(esc(Fechas.largo(dia.getKey())));
            if (dia.getKey().equals(LocalDate.now())) {
                sb.append(" <span style=\"color:#6b7280;font-weight:normal\">(hoy)</span>");
            }
            sb.append("</h3>");
            for (Ocurrencia o : pendientes) {
                sb.append(item(o));
            }
        }
        if (!hayAlgo) {
            sb.append("<p>No tienes nada pendiente en estos días.</p>");
        }
        sb.append("<p style=\"margin-top:28px;font-size:12px;color:#9ca3af\">Enviado por Krono cada domingo.</p>");
        sb.append("</div>");
        return sb.toString();
    }

    private static String item(Ocurrencia o) {
        CategoriaCalendario c = o.categoria();
        StringBuilder sb = new StringBuilder();
        sb.append("<div style=\"margin:0 0 10px;padding-left:10px;border-left:4px solid ")
                .append(c.colorHex()).append("\">");
        sb.append("<div style=\"font-size:14px\">");
        if (o.hora() != null) {
            sb.append("<b>").append(Fechas.hora(o.hora())).append("</b> · ");
        }
        if (o.prioritaria()) {
            sb.append("<span style=\"color:#FF5A5F\">★</span> ");
        }
        sb.append(esc(o.titulo()));
        if (o.etiqueta() != null) {
            sb.append(" <span style=\"color:#6b7280\">[").append(esc(o.etiqueta())).append("]</span>");
        }
        if (o.monto() != null) {
            sb.append(" · <b>").append(esc(Fechas.dinero(o.monto()))).append("</b>");
        }
        sb.append("</div>");
        sb.append("<div style=\"font-size:12px;color:#6b7280\">").append(esc(c.nombre()));
        if (o.detalle() != null && !o.detalle().isBlank()) {
            sb.append(" · ").append(esc(o.detalle()));
        }
        sb.append("</div></div>");
        return sb.toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
