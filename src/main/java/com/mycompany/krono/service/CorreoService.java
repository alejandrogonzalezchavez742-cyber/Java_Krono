package com.mycompany.krono.service;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.Reader;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Date;
import java.util.Properties;

/**
 * Envío de correos por el SMTP de Gmail.
 *
 * La cuenta se lee de %USERPROFILE%\.krono\correo.properties (fuera del código y del repositorio):
 * {@code activo}, {@code correo}, {@code destinatario} y {@code password}, que debe ser una
 * contraseña de aplicación de Google, no la contraseña normal de la cuenta.
 */
public class CorreoService {

    private static final Path ARCHIVO = Path.of(System.getProperty("user.home"), ".krono", "correo.properties");

    /** Datos de la cuenta; null si el archivo no existe, está incompleto o tiene activo=false. */
    public record Cuenta(String correo, String destinatario, String password) {
    }

    public static Cuenta cuenta() {
        if (!Files.exists(ARCHIVO)) {
            return null;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(ARCHIVO, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            System.err.println("[Krono] No se pudo leer correo.properties: " + e.getMessage());
            return null;
        }
        String correo = p.getProperty("correo", "").trim();
        String password = p.getProperty("password", "").replace(" ", "");
        String destinatario = p.getProperty("destinatario", correo).trim();
        if (!Boolean.parseBoolean(p.getProperty("activo", "true").trim())
                || correo.isEmpty() || password.isEmpty() || destinatario.isEmpty()) {
            return null;
        }
        return new Cuenta(correo, destinatario, password);
    }

    /** Envía un correo HTML. Bloquea unos segundos: no llamar desde el hilo de JavaFX. */
    public void enviarHtml(Cuenta cuenta, String asunto, String html) throws MessagingException {
        Properties props = new Properties();
        props.put("mail.smtp.host", "smtp.gmail.com");
        props.put("mail.smtp.port", "587");
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.connectiontimeout", "15000");
        props.put("mail.smtp.timeout", "15000");
        props.put("mail.smtp.writetimeout", "15000");

        Session sesion = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(cuenta.correo(), cuenta.password());
            }
        });

        MimeMessage m = new MimeMessage(sesion);
        try {
            m.setFrom(new InternetAddress(cuenta.correo(), "Krono", "UTF-8"));
        } catch (UnsupportedEncodingException e) {
            m.setFrom(new InternetAddress(cuenta.correo()));
        }
        m.setRecipients(Message.RecipientType.TO, InternetAddress.parse(cuenta.destinatario()));
        m.setSubject(asunto, "UTF-8");
        m.setSentDate(new Date());
        m.setContent(html, "text/html; charset=UTF-8");
        Transport.send(m);
    }
}
