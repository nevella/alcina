package cc.alcina.framework.servlet.environment;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import javax.servlet.http.Cookie;

import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.FormatBuilder;
import cc.alcina.framework.entity.Configuration;
import cc.alcina.framework.entity.SEUtilities;
import cc.alcina.framework.servlet.component.romcom.protocol.EnvelopeDispatcher;
import cc.alcina.framework.servlet.component.romcom.protocol.MessageTransportLayer;
import cc.alcina.framework.servlet.component.romcom.protocol.Mutations;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.AwaitRemote;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentRequest;
import cc.alcina.framework.servlet.component.romcom.protocol.StringProtocol;
import cc.alcina.framework.servlet.component.romcom.server.RemoteComponentProtocolServer.RequestToken;
import cc.alcina.framework.servlet.environment.MessageTransportLayerServer.AggregateDispatcher.DispatchableToken;
import cc.alcina.framework.servlet.servlet.HttpContext;

/**
 * <p>
 * The server end of the message transport layer
 *
 * <p>
 * FIXME - synchronisation could be cleaner - there are two distinct areas
 * (envelopes; unacknowledged messages) - is there some formal documentation
 * around sync validation?
 *
 * <p>
 * FIXME - perf - some of the logging is heavyweight - use some conditional form
 *
 * @see {@link MessageBatcher} - performance optimiser, which batches messages
 *      such as interleaved invoke/js and mutation
 *
 *
 */
/*
 * synchronization - basically most things synchronize on the top-level instance
 * (MessageTransportLayerServer) instance. Calls are quick + infrequent, and
 * finer-grained locks caused deadlocks
 *
 * On a completely different note, note that you want http/2 - http/1.1 limit of
 * 6 connections will cause eventual packet/message backlog if generating gt 6
 * messages per [latency cycle], since 6 is the standard max tcp conns per
 * tab/remotedomain
 */
class MessageTransportLayerServer extends MessageTransportLayer {
	class SendChannelImpl extends SendChannel {
		/**
		 * See {@link MessageTransportLayerServer#onReceivedToken} - we want to
		 * only have one higher-level operation accessing the envelopeDispatcher
		 */
		@Override
		public void conditionallySend() {
			synchronized (MessageTransportLayerServer.this) {
				super.conditionallySend();
			}
		}

		@Override
		protected void send(Message message) {
			batcher.add(message);
		}

		/*
		 * future - re-implement to allow MessageBatcherServer to access this
		 * method
		 */
		@Override
		protected void send(List<Message> messages) {
			super.send(messages);
		}
	}

	static final Configuration.Key RECEIVE_DELAY = Configuration
			.key("receiveDelay");

	class ReceiveChannelImpl extends ReceiveChannel {
		public Date lastEnvelopeReceived = new Date(0);

		@Override
		public void onEnvelopeReceived(MessageEnvelope envelope) {
			if (RECEIVE_DELAY.intValue() != 0) {
				SEUtilities.sleep(RECEIVE_DELAY.intValue());
			}
			lastEnvelopeReceived = new Date();
			super.onEnvelopeReceived(envelope);
		}

		@Override
		protected Message.Handler handler(Message message) {
			return Registry.impl(MessageHandlerServer.class,
					message.getClass());
		}
	}

	/**
	 * Thread access - check
	 */
	static class AggregateDispatcher extends EnvelopeDispatcher {
		static class ExceptionTest extends AggregateDispatcher {
			ExceptionTest(MessageTransportLayerServer transportLayer) {
				super(transportLayer);
			}

			@Override
			protected void dispatch(List<MessageToken> sendMessages,
					List<MessageToken> receivedMessages) {
				synchronized (transportLayer) {
					if (Math.random() < 0.1) {
						MessageEnvelope envelope = createEnvelope(sendMessages,
								receivedMessages);
						Ax.err("Simulate transport issue - dropping %s",
								envelope);
						RequestToken dispatchableToken = getPreferredDispatchableTokenAndRemoveFromAvailable();
						dispatchableToken.latch.countDown();
						return;
					} else {
						super.dispatch(sendMessages, receivedMessages);
					}
				}
			}
		}

		List<DispatchableToken> dispatchableTokens = new ArrayList<>();

		class DispatchableToken {
			RequestToken token;

			DispatchableToken(RequestToken token) {
				this.token = token;
			}

			boolean isAwaiter() {
				return token.request.messageEnvelope.messages.stream()
						.anyMatch(message -> message instanceof AwaitRemote);
			}
		}

		@Override
		public String toDebugString() {
			synchronized (transportLayer) {
				return dispatchableTokens.stream()
						.map(t -> Ax.format("%s\n\t%s",
								t.token.request.messageEnvelope
										.toTransportDebugString(),
								t.token.request.messageEnvelope
										.toMessageSummaryString()))
						.collect(Collectors.joining("\n"));
			}
		}

		// FIXME - DOC - this is really the key for metadata exchange
		RequestToken getPreferredDispatchableTokenAndRemoveFromAvailable() {
			synchronized (transportLayer) {
				DispatchableToken dispatchable = getPreferredDispatchableToken();
				dispatchableTokens.remove(dispatchable);
				return dispatchable.token;
			}
		}

		DispatchableToken getPreferredDispatchableToken() {
			synchronized (transportLayer) {
				DispatchableToken dispatchable = null;
				// second awaiter, if > 1 awaiters
				dispatchable = dispatchableTokens.stream()
						.filter(token -> token.isAwaiter()).skip(1).findFirst()
						.orElse(null);
				// try non-awaiter
				if (dispatchable == null) {
					dispatchable = dispatchableTokens.stream()
							.filter(token -> !token.isAwaiter()).findFirst()
							.orElse(null);
				}
				if (dispatchable == null) {
					// fall through to the awaiter
					dispatchable = dispatchableTokens.stream()
							.filter(token -> token.isAwaiter()).findFirst()
							.orElse(null);
				}
				return dispatchable;
			}
		}

		// FIXME - DOC - this is really the key for metadata exchange [#2]
		@Override
		protected boolean shouldSendReceiveChannelMetadata() {
			synchronized (transportLayer) {
				return dispatchableTokens.stream()
						.filter(token -> token.isAwaiter()).count() > 1;
			}
		}

		/*
		 * Sync - all operations/calls should be synchronized on the
		 * transportLayer instance
		 */
		AggregateDispatcher(MessageTransportLayerServer transportLayer) {
			super(transportLayer);
		}

		@Override
		protected boolean isDispatchAvailable() {
			synchronized (transportLayer) {
				return dispatchableTokens.size() > 0;
			}
		}

		@Override
		protected void dispatch(List<MessageToken> sendMessages,
				List<MessageToken> receivedMessages) {
			synchronized (transportLayer) {
				MessageEnvelope envelope = createEnvelope(sendMessages,
						receivedMessages);
				RequestToken dispatchableToken = getPreferredDispatchableTokenAndRemoveFromAvailable();
				dispatchableToken.response.messageEnvelope = envelope;
				dispatchableToken.response.session = dispatchableToken.request.session;
				dispatchableToken.latch.countDown();
			}
		}

		/*
		 * any superfluous requests (not needed for return dispatch) will be
		 * returned (not here, but during this execution cycle by shouldFlush).
		 * In particular, a second AwaiteResponse will be returned immediately,
		 * completing the client/server metadata exchange
		 */
		void registerAvailableTokenForResponse(RequestToken token) {
			synchronized (transportLayer) {
				DispatchableToken dispatchable = new DispatchableToken(token);
				dispatchableTokens.add(dispatchable);
			}
		}

		/*
		 * Allow at most one awaiter, one or zero non-awaiters.
		 */
		boolean shouldFlush(boolean flushAllNonAwaiters) {
			// etransportLayer is the monitor for dispatch
			synchronized (transportLayer) {
				return dispatchableTokens.stream()
						.filter(token -> !token.isAwaiter())
						.count() > (flushAllNonAwaiters ? 0 : 1)
						|| dispatchableTokens.stream()
								.filter(token -> token.isAwaiter()).count() > 1;
			}
		}

		boolean hasDispatchers() {
			synchronized (transportLayer) {
				return dispatchableTokens.size() > 0;
			}
		}

		public HttpContext getActiveHttpContext() {
			DispatchableToken token = getPreferredDispatchableToken();
			return new HttpContext(token.token.servletRequest,
					token.token.servletResponse);
		}
	}

	long start = System.currentTimeMillis();

	SendChannelImpl sendChannel;

	ReceiveChannelImpl receiveChannel;

	AggregateDispatcher aggregateDispatcher;

	MessageBatcherServer batcher;

	StringProtocol.Cache stringProtocolCache;

	@Override
	public StringProtocol.Cache getStringProtocolCache() {
		return stringProtocolCache;
	}

	MessageTransportLayerServer(StringProtocol.Cache stringProtocolCache) {
		this.stringProtocolCache = stringProtocolCache;
		sendChannel = new SendChannelImpl();
		receiveChannel = new ReceiveChannelImpl();
		aggregateDispatcher = new AggregateDispatcher(this);
		batcher = new MessageBatcherServer();
	}

	void onFinish() {
		synchronized (this) {
			while (aggregateDispatcher.hasDispatchers()) {
				sendChannel.unconditionallySend();
			}
		}
	}

	@Override
	protected SendChannel sendChannel() {
		return sendChannel;
	}

	@Override
	protected SendChannelId sendChannelId() {
		return SendChannelId.SERVER_TO_CLIENT;
	}

	@Override
	protected EnvelopeDispatcher envelopeDispatcher() {
		return aggregateDispatcher;
	}

	@Override
	protected ReceiveChannel receiveChannel() {
		return receiveChannel;
	}

	long lifetimeMs() {
		return System.currentTimeMillis() - start;
	}

	/*
	 * If the envelope contains a startup packet, this will be false - so the
	 * new clientInstanceUid (session) in this envelope will clobber other
	 * sessions for the same logical Component, if any
	 */
	boolean isValidateClientInstanceUid(RemoteComponentRequest request) {
		return request.messageEnvelope.messages.stream().anyMatch(
				message -> handlerFor(message).isValidateClientInstanceUid());
	}

	MessageHandlerServer<?> handlerFor(Message message) {
		return Registry.impl(MessageHandlerServer.class, message.getClass());
	}

	/*
	 *
	 * Threading - this is not on the execution thread, so synchronized (it's
	 * just a quick routing of incoming data). This synchronizes on the envelope
	 * dispatcher to ensure no races with
	 *
	 */
	void onReceivedToken(RequestToken token) {
		synchronized (this) {
			/*
			 * distribute etc incoming messages
			 */
			receiveChannel().onEnvelopeReceived(token.request.messageEnvelope);
			/*
			 * register the associated HttpServletResponse for use as a protocol
			 * response
			 */
			aggregateDispatcher.registerAvailableTokenForResponse(token);
			/*
			 * ensure the dispatcher doesn't have too many in-flight requests
			 * queued
			 */
			conditionallyFlushDispatcher(false);
			sendChannel.conditionallySend();
		}
	}

	void conditionallyFlushDispatcher(boolean flushAllNonAwaiters) {
		while (aggregateDispatcher.shouldFlush(flushAllNonAwaiters)) {
			sendChannel.unconditionallySend();
		}
	}

	Date getLastEnvelopeReceived() {
		return receiveChannel.lastEnvelopeReceived;
	}

	/*
	 * For easier debugging, wait until this point to flush any non-awaiter
	 * envelopes. That'll ensure that, in the normal case, the http roundtrip
	 * contains the incoming message and any response messages
	 *
	 * Calls to this method will be immediately preceded by
	 * environment.access().flush();
	 */
	void flush() {
		batcher.flush();
	}

	/**
	 * <p>
	 * THe batcher groups as many messages as possible before sending, to
	 * improve performance.
	 * <p>
	 * Invariants are:
	 * <ul>
	 * <li>Outgoing messages must be sent once all incoming messages are
	 * processed
	 * <li>Callers of message.send guarantee that mutations are flushed (and the
	 * mutation message added, if any) before any dom-related message (i.e.
	 * invoke) are enqueued
	 * <li>Outgoing messages must be sent if a synchronous client response is
	 * required (i.e. invoke/sync was called)
	 * <li>Effectively this means an interleaved sequence of [invoke, mutation]
	 * messages are sent
	 * </ul>
	 */
	class MessageBatcherServer {
		void flush() {
			synchronized (MessageBatcherServer.this) {
				List<Message> toSend = messages;
				messages = new ArrayList<>();
				sendChannel.send(toSend);
				conditionallyFlushDispatcher(true);
			}
		}

		List<Message> messages = new ArrayList<>();

		void add(Message message) {
			synchronized (MessageBatcherServer.this) {
				messages.add(message);
			}
		}

		boolean hasPendingMutations() {
			synchronized (MessageBatcherServer.this) {
				return messages.stream().anyMatch(m -> m instanceof Mutations);
			}
		}
	}

	String toStateDebugString() {
		FormatBuilder format = new FormatBuilder();
		format.line("Messages:");
		List<MessageToken> snapshotActiveMessages = sendChannel
				.snapshotActiveMessages();
		snapshotActiveMessages.stream().map(MessageToken::toDebugString)
				.forEach(format::line);
		format.line("Envelopes:");
		synchronized (this) {
			format.line(envelopeDispatcher().toDebugString());
		}
		return format.toString();
	}

	/*
	 * FIXME - romcom/http - this should be extended? Also cache last cookies
	 * (or loop) in cases where there's no awaiter
	 */
	public Cookie[] getCookies() {
		DispatchableToken token = aggregateDispatcher
				.getPreferredDispatchableToken();
		if (token != null) {
			return token.token.servletRequest.getCookies();
		} else {
			return null;
		}
	}

	boolean hasPendingMutations() {
		return batcher.hasPendingMutations();
	}

	public HttpContext getActiveHttpContext() {
		return aggregateDispatcher.getActiveHttpContext();
	}
}
