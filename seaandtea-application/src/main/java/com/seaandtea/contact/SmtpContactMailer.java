package com.seaandtea.contact;

import com.seaandtea.entity.ContactMessage;
import com.seaandtea.service.ContactMailer;
import com.seaandtea.service.ContactPlainText;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class SmtpContactMailer implements ContactMailer {

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String inbox;

    public SmtpContactMailer(
            JavaMailSender mailSender,
            @Value("${spring.mail.username:}") String fromAddress,
            @Value("${contact.inbox:info@seaandtea.com}") String inbox) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress == null ? "" : fromAddress.trim();
        this.inbox = inbox == null || inbox.isBlank() ? "info@seaandtea.com" : inbox.trim();
    }

    @Override
    public boolean send(ContactMessage message) {
        if (fromAddress.isBlank()) {
            log.warn("MAIL_USERNAME is not set, so contact message {} was not emailed", message.getId());
            return false;
        }
        if (!ContactPlainText.headerSafe(message.getEmail()) || !ContactPlainText.headerSafe(message.getSubject())) {
            log.warn("Contact message {} was not emailed because the subject or reply address was unsafe", message.getId());
            return false;
        }
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(fromAddress);
        mail.setTo(inbox);
        mail.setReplyTo(message.getEmail());
        mail.setSubject("Website message: " + message.getSubject());
        mail.setText("""
                Name: %s
                Email: %s
                Subject: %s

                %s
                """.formatted(message.getName(), message.getEmail(), message.getSubject(), message.getMessage()));
        mailSender.send(mail);
        log.info("Contact message {} emailed to {}", message.getId(), inbox);
        return true;
    }
}
