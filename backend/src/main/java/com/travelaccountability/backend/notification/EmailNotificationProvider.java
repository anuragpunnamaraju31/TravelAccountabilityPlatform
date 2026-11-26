package com.travelaccountability.backend.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * E-mail delivery. Sends through JavaMail only when an SMTP host is configured
 * ({@code spring.mail.host}) and a sender address is set ({@code app.notifications.email.from});
 * otherwise it records the dispatch and logs that fact, without the recipient or the message content.
 */
@Component
public class EmailNotificationProvider implements NotificationProvider {

	private static final Logger log = LoggerFactory.getLogger(EmailNotificationProvider.class);

	private final ObjectProvider<JavaMailSender> mailSender;
	private final String from;

	public EmailNotificationProvider(ObjectProvider<JavaMailSender> mailSender,
			@Value("${app.notifications.email.from:}") String from) {
		this.mailSender = mailSender;
		this.from = from == null ? "" : from.trim();
	}

	@Override
	public NotificationChannel channel() {
		return NotificationChannel.EMAIL;
	}

	@Override
	public DeliveryOutcome deliver(NotificationMessage message) {
		JavaMailSender sender = mailSender.getIfAvailable();
		if (sender == null || from.isEmpty()) {
			log.info("Notification {} recorded; e-mail delivery is not configured (no SMTP host or sender).",
					message.notificationId());
			return DeliveryOutcome.LOGGED_ONLY;
		}
		SimpleMailMessage mail = new SimpleMailMessage();
		mail.setFrom(from);
		mail.setTo(message.recipient());
		mail.setSubject(message.subject());
		mail.setText(message.body());
		sender.send(mail);
		log.info("Notification {} sent by e-mail.", message.notificationId());
		return DeliveryOutcome.SENT;
	}
}
