package com.grupone.maintenance.service;

import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/**
 * Envia correos por SMTP. Si no hay servidor configurado (spring.mail.host
 * vacio) no envia nada y devuelve {@code false}: el aviso queda registrado
 * como "simulado" para que el sistema siga funcionando en desarrollo.
 */
@Component
public class MailGateway {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String from;

    public MailGateway(ObjectProvider<JavaMailSender> mailSender,
                       @Value("${app.notifications.from:Grupo NE <no-reply@grupone.local>}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    public boolean isConfigured() {
        return mailSender.getIfAvailable() != null;
    }

    /**
     * @return true si se entrego al servidor; false si no hay servidor configurado
     * @throws IllegalStateException si el servidor rechaza el mensaje
     */
    public boolean send(String to, String subject, String text, String html) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            return false;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(from);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text, html);
            sender.send(message);
            return true;
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo enviar el correo a " + to + ": " + ex.getMessage(), ex);
        }
    }
}
