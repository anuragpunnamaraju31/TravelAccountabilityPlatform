package com.travelaccountability.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.travelaccountability.backend.notification.NotificationProvider.DeliveryOutcome;
import com.travelaccountability.backend.notification.NotificationProvider.NotificationMessage;
import com.travelaccountability.backend.security.AuthenticatedUser;
import com.travelaccountability.backend.testsupport.InMemoryRepository;
import com.travelaccountability.backend.user.User;
import com.travelaccountability.backend.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class NotificationServiceTest {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-01T09:00:00Z"), ZoneOffset.UTC);

	private final UserRepository users = InMemoryRepository.create(UserRepository.class);
	private final NotificationRepository repository = InMemoryRepository.create(NotificationRepository.class);

	@BeforeEach
	void signIn() {
		User u = users.save(new User("owner@example.test", "hash", "Owner"));
		SecurityContextHolder.getContext().setAuthentication(
				new UsernamePasswordAuthenticationToken(new AuthenticatedUser(u.getId(), u.getEmail()), null, List.of()));
	}

	@AfterEach
	void signOut() {
		SecurityContextHolder.clearContext();
	}

	@SuppressWarnings("unchecked")
	private static EmailNotificationProvider emailProvider(JavaMailSender sender, String from) {
		ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
		when(provider.getIfAvailable()).thenReturn(sender);
		return new EmailNotificationProvider(provider, from);
	}

	@Test
	void withoutSmtpConfigurationTheDispatchIsRecordedAndLoggedNotSent() {
		var service = new NotificationService(repository, users, List.of(emailProvider(null, "")), CLOCK);

		Notification n = service.send(null, NotificationChannel.EMAIL, "Subject", "Body");

		assertThat(n.getStatus()).isEqualTo(NotificationStatus.LOGGED);
		assertThat(n.getSentAt()).isNull();
		assertThat(n.getScheduledFor()).isEqualTo(CLOCK.instant());
		assertThat(service.listForCurrentUser()).hasSize(1);
	}

	@Test
	void senderWithoutFromAddressStillOnlyLogs() {
		JavaMailSender sender = mock(JavaMailSender.class);
		var service = new NotificationService(repository, users, List.of(emailProvider(sender, " ")), CLOCK);

		assertThat(service.send(null, NotificationChannel.EMAIL, "S", "B").getStatus()).isEqualTo(NotificationStatus.LOGGED);
		verify(sender, never()).send(any(SimpleMailMessage.class));
	}

	@Test
	void withSmtpConfiguredTheMessageIsSentThroughJavaMail() {
		JavaMailSender sender = mock(JavaMailSender.class);
		var service = new NotificationService(repository, users, List.of(emailProvider(sender, "noreply@example.test")),
				CLOCK);

		Notification n = service.send(null, NotificationChannel.EMAIL, "Hello", "World");

		assertThat(n.getStatus()).isEqualTo(NotificationStatus.SENT);
		assertThat(n.getSentAt()).isEqualTo(CLOCK.instant());
		org.mockito.ArgumentCaptor<SimpleMailMessage> sent = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
		verify(sender).send(sent.capture());
		assertThat(sent.getValue().getTo()).containsExactly("owner@example.test");
		assertThat(sent.getValue().getFrom()).isEqualTo("noreply@example.test");
		assertThat(sent.getValue().getSubject()).isEqualTo("Hello");
	}

	@Test
	void deliveryFailureIsRecordedAsFailedWithoutThrowing() {
		NotificationProvider broken = new NotificationProvider() {
			@Override
			public NotificationChannel channel() {
				return NotificationChannel.EMAIL;
			}

			@Override
			public DeliveryOutcome deliver(NotificationMessage message) {
				throw new IllegalStateException("smtp down");
			}
		};
		var service = new NotificationService(repository, users, List.of(broken), CLOCK);

		assertThat(service.send(null, NotificationChannel.EMAIL, "S", "B").getStatus()).isEqualTo(NotificationStatus.FAILED);
	}

	@Test
	void missingProviderIsRecordedAsFailed() {
		var service = new NotificationService(repository, users, List.of(), CLOCK);
		assertThat(service.send(null, NotificationChannel.EMAIL, "S", "B").getStatus()).isEqualTo(NotificationStatus.FAILED);
	}

	@Test
	void overlongSubjectsAreTruncatedToTheColumnLength() {
		var service = new NotificationService(repository, users, List.of(emailProvider(null, "")), CLOCK);
		assertThat(service.send(null, NotificationChannel.EMAIL, "s".repeat(500), "B").getSubject()).hasSize(200);
	}
}
