package es.upm.grise.subscriptionService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import es.upm.grise.subscriptionService.exceptions.ExistingUserException;
import es.upm.grise.subscriptionService.exceptions.NonExistingUserException;
import es.upm.grise.subscriptionService.exceptions.NullUserException;
import es.upm.grise.subscriptionService.exceptions.UserDoesNotHaveEmailException;

class SubscriptionServiceTest {

	private static final String LOST_MESSAGE_TEXT = "Ha perdido ud. un mensaje";

	private EmailService emailService;
	private SubscriptionService subscriptionService;
	private Message message;

	@BeforeEach
	public void setUp() {
		emailService = mock(EmailService.class);
		subscriptionService = new SubscriptionService(emailService);
		message = new Message(1L, "Hola");
	}

	private User mockUser(Delivery delivery) {
		User user = mock(User.class);
		when(user.getDelivery()).thenReturn(delivery);
		when(user.getEmail()).thenReturn("user@upm.es");
		return user;
	}

	// Message no expone su texto, así que se lee por reflexión.
	private String textOf(Message message) throws Exception {
		Field field = Message.class.getDeclaredField("message");
		field.setAccessible(true);
		return (String) field.get(message);
	}

	@Test
	public void subscriberListIsEmptyAfterInitialization() {
		assertTrue(subscriptionService.getSubscribers().isEmpty());
	}

	@Test
	public void addSubscriberAddsUserToSubscribers() throws Exception {
		User user = new User(Delivery.EMAIL, "user@upm.es");

		subscriptionService.addSubscriber(user);

		assertEquals(1, subscriptionService.getSubscribers().size());
		assertTrue(subscriptionService.getSubscribers().contains(user));
	}

	@Test
	public void addSubscriberKeepsEveryAddedUser() throws Exception {
		User first = new User(Delivery.EMAIL, "first@upm.es");
		User second = new User(Delivery.LOCAL, "second@upm.es");

		subscriptionService.addSubscriber(first);
		subscriptionService.addSubscriber(second);

		assertEquals(2, subscriptionService.getSubscribers().size());
		assertTrue(subscriptionService.getSubscribers().contains(first));
		assertTrue(subscriptionService.getSubscribers().contains(second));
	}

	@Test
	public void addSubscriberWithNullUserThrowsNullUserException() {
		assertThrows(NullUserException.class, () -> subscriptionService.addSubscriber(null));
		assertTrue(subscriptionService.getSubscribers().isEmpty());
	}

	@Test
	public void addSubscriberWithAlreadySubscribedUserThrowsExistingUserException() throws Exception {
		User user = new User(Delivery.EMAIL, "user@upm.es");
		subscriptionService.addSubscriber(user);

		assertThrows(ExistingUserException.class, () -> subscriptionService.addSubscriber(user));
		assertEquals(1, subscriptionService.getSubscribers().size());
	}

	@Test
	public void addSubscriberWithEmailDeliveryAndNullEmailThrowsUserDoesNotHaveEmailException() {
		User user = new User(Delivery.EMAIL, null);

		assertThrows(UserDoesNotHaveEmailException.class, () -> subscriptionService.addSubscriber(user));
		assertTrue(subscriptionService.getSubscribers().isEmpty());
	}

	@Test
	public void addSubscriberWithDoNotDeliverAndNullEmailThrowsUserDoesNotHaveEmailException() {
		User user = new User(Delivery.DO_NOT_DELIVER, null);

		assertThrows(UserDoesNotHaveEmailException.class, () -> subscriptionService.addSubscriber(user));
		assertTrue(subscriptionService.getSubscribers().isEmpty());
	}

	@Test
	public void addSubscriberWithLocalDeliveryDoesNotCheckEmail() throws Exception {
		User user = new User(Delivery.LOCAL, null);

		subscriptionService.addSubscriber(user);

		assertTrue(subscriptionService.getSubscribers().contains(user));
	}

	@Test
	public void removeSubscriberRemovesUserFromSubscribers() throws Exception {
		User user = new User(Delivery.EMAIL, "user@upm.es");
		subscriptionService.addSubscriber(user);

		subscriptionService.removeSubscriber(user);

		assertFalse(subscriptionService.getSubscribers().contains(user));
		assertTrue(subscriptionService.getSubscribers().isEmpty());
	}

	@Test
	public void removeSubscriberKeepsTheOtherSubscribers() throws Exception {
		User removed = new User(Delivery.EMAIL, "removed@upm.es");
		User kept = new User(Delivery.EMAIL, "kept@upm.es");
		subscriptionService.addSubscriber(removed);
		subscriptionService.addSubscriber(kept);

		subscriptionService.removeSubscriber(removed);

		assertEquals(1, subscriptionService.getSubscribers().size());
		assertTrue(subscriptionService.getSubscribers().contains(kept));
	}

	@Test
	public void removeSubscriberWithNullUserThrowsNullUserException() {
		assertThrows(NullUserException.class, () -> subscriptionService.removeSubscriber(null));
	}

	@Test
	public void removeSubscriberWithUnsubscribedUserThrowsNonExistingUserException() {
		User user = new User(Delivery.EMAIL, "user@upm.es");

		assertThrows(NonExistingUserException.class, () -> subscriptionService.removeSubscriber(user));
	}

	@Test
	public void removeSubscriberTwiceThrowsNonExistingUserException() throws Exception {
		User user = new User(Delivery.EMAIL, "user@upm.es");
		subscriptionService.addSubscriber(user);
		subscriptionService.removeSubscriber(user);

		assertThrows(NonExistingUserException.class, () -> subscriptionService.removeSubscriber(user));
	}

	@Test
	public void sendMessageSendsEmailToEveryEmailSubscriber() throws Exception {
		User first = mockUser(Delivery.EMAIL);
		User second = mockUser(Delivery.EMAIL);
		subscriptionService.addSubscriber(first);
		subscriptionService.addSubscriber(second);

		subscriptionService.sendMessage(message);

		verify(emailService).sendMessage(first, message);
		verify(emailService).sendMessage(second, message);
		verify(first, never()).saveMessage(any());
		verify(second, never()).saveMessage(any());
	}

	@Test
	public void sendMessageStoresMessageForLocalSubscriberWithoutEmail() throws Exception {
		User user = mockUser(Delivery.LOCAL);
		subscriptionService.addSubscriber(user);

		subscriptionService.sendMessage(message);

		verify(user).saveMessage(message);
		verifyNoInteractions(emailService);
	}

	@Test
	public void sendMessageStoresLostMessageNoticeForDoNotDeliverSubscriber() throws Exception {
		User user = mockUser(Delivery.DO_NOT_DELIVER);
		subscriptionService.addSubscriber(user);

		subscriptionService.sendMessage(message);

		ArgumentCaptor<Message> saved = ArgumentCaptor.forClass(Message.class);
		verify(user).saveMessage(saved.capture());
		assertNotSame(message, saved.getValue());
		assertEquals(message.getId(), saved.getValue().getId());
		assertEquals(LOST_MESSAGE_TEXT, textOf(saved.getValue()));
		verifyNoInteractions(emailService);
	}

	@Test
	public void sendMessageWithoutSubscribersReturnsZero() {
		assertEquals(0, subscriptionService.sendMessage(message));
		verifyNoInteractions(emailService);
	}

	@Test
	public void sendMessageReturnsZeroWhenNoMessageIsDiscarded() throws Exception {
		subscriptionService.addSubscriber(mockUser(Delivery.EMAIL));
		subscriptionService.addSubscriber(mockUser(Delivery.LOCAL));

		assertEquals(0, subscriptionService.sendMessage(message));
	}

	@Test
	public void sendMessageReturnsNumberOfDiscardedMessages() throws Exception {
		subscriptionService.addSubscriber(mockUser(Delivery.EMAIL));
		subscriptionService.addSubscriber(mockUser(Delivery.DO_NOT_DELIVER));
		subscriptionService.addSubscriber(mockUser(Delivery.LOCAL));
		subscriptionService.addSubscriber(mockUser(Delivery.DO_NOT_DELIVER));

		assertEquals(2, subscriptionService.sendMessage(message));
	}

	@Test
	public void sendMessageDoesNotReachRemovedSubscriber() throws Exception {
		User user = mockUser(Delivery.EMAIL);
		subscriptionService.addSubscriber(user);
		subscriptionService.removeSubscriber(user);

		subscriptionService.sendMessage(message);

		verifyNoInteractions(emailService);
	}

}
