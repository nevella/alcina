package cc.alcina.framework.servlet.component.romcom.client.common.logic;

import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

import com.google.gwt.core.client.GWT;
import com.google.gwt.core.client.RunAsyncCallback;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.WindowState;
import com.google.gwt.dom.client.mutations.ElementSelectionRangeRecord;
import com.google.gwt.dom.client.mutations.SelectionRecord;
import com.google.gwt.http.client.Request;
import com.google.gwt.http.client.RequestBuilder;
import com.google.gwt.http.client.RequestCallback;
import com.google.gwt.http.client.Response;
import com.google.gwt.user.client.Window;

import cc.alcina.framework.common.client.WrappedRuntimeException;
import cc.alcina.framework.common.client.logic.reflection.Registration;
import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.meta.Feature;
import cc.alcina.framework.common.client.process.ProcessObserver;
import cc.alcina.framework.common.client.serializer.ReflectiveSerializer;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.Topic;
import cc.alcina.framework.gwt.client.util.ClientUtils;
import cc.alcina.framework.servlet.component.romcom.Feature_Romcom_Impl;
import cc.alcina.framework.servlet.component.romcom.client.RemoteObjectModelComponentClient;
import cc.alcina.framework.servlet.component.romcom.client.RemoteObjectModelComponentState;
import cc.alcina.framework.servlet.component.romcom.protocol.MessageTransportLayer.MessageHistory;
import cc.alcina.framework.servlet.component.romcom.protocol.MessageTransportLayer.MessageToken;
import cc.alcina.framework.servlet.component.romcom.protocol.MutationConflictResolution;
import cc.alcina.framework.servlet.component.romcom.protocol.Mutations;
import cc.alcina.framework.servlet.component.romcom.protocol.OffsetProtocol;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.AfterHandled;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.BeforeHandled;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.EnvironmentInitComplete;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.Startup;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.WindowStateUpdate;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentRequest;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentResponse;
import cc.alcina.framework.servlet.component.romcom.protocol.StringProtocol;
import cc.alcina.framework.servlet.component.romcom.server.RemoteComponentProtocolServer;

/*
 * Nice thing about statics is they *ensure* statelessness
 * 
 * TODO - romcom - handle network issue retry (client and server)
 */
@Registration.Singleton
public class ClientRpc {
	enum ExceptionState {
		ok, err_recoverable, err_finished
	}

	class ExceptionHandler
			implements BiConsumer<RemoteComponentRequest, Throwable> {
		ExceptionState state = ExceptionState.ok;

		@Override
		public void accept(RemoteComponentRequest t, Throwable u) {
			if (u instanceof StatusCodeException) {
				int statusCode = ((StatusCodeException) u).httpResponse
						.getStatusCode();
				switch (statusCode) {
				case 0:
				case 404:
					setState(ExceptionState.err_recoverable);
					get().awaitDelay++;
					break;
				default:
					setState(ExceptionState.err_finished);
					RemoteObjectModelComponentState.get().finished = true;
					break;
				}
			}
		}

		void setState(ExceptionState state) {
			ExceptionState old_state = this.state;
			this.state = state;
			if (state != old_state) {
				ui.messageStateRouter.clearRpcStateMessage();
				String message = null;
				switch (state) {
				case ok:
					// just remove, as above
					break;
				case err_finished:
					message = "Unrecoverable exception";
					break;
				case err_recoverable:
					message = "Network/host unreachable";
					break;
				default:
					throw new UnsupportedOperationException();
				}
				if (message != null) {
					ui.messageStateRouter.displayRpcStateMessage(message);
				}
			}
		}

		void onSuccessReceived() {
			setState(ExceptionState.ok);
		}
	}

	static class StatusCodeException extends Exception {
		Response httpResponse;

		StatusCodeException(Response httpResponse) {
			this.httpResponse = httpResponse;
		}
	}

	public static void runAsync(Class clazz, Runnable runnable) {
		GWT.runAsync(clazz, new RunAsyncCallback() {
			@Override
			public void onFailure(Throwable reason) {
				throw new WrappedRuntimeException(reason);
			}

			@Override
			public void onSuccess() {
				runnable.run();
			}
		});
	}

	public static RunAsyncCallback runAsyncCallback(Runnable runnable) {
		return new RunAsyncCallback() {
			@Override
			public void onFailure(Throwable reason) {
				throw new WrappedRuntimeException(reason);
			}

			@Override
			public void onSuccess() {
				runnable.run();
			}
		};
	}

	public static ClientRpc get() {
		return Registry.impl(ClientRpc.class);
	}

	static void send(Message message) {
		get().prepareMessage(message);
		get().transportLayer.sendMessage(message);
	}

	/*
	 * probably move all this to the transport...
	 */
	static Request submitRequest(RemoteComponentRequest request,
			BiConsumer<RemoteComponentRequest, Throwable> errorHandler,
			Topic<Request> calledSignal) {
		return get().submitRequest0(request, errorHandler, calledSignal);
	}

	int awaitDelay = 0;

	ElementSelectionRangeRecord lastElementSelectionRangeMutation;

	SelectionRecord lastSelectionRecord;

	MessageTransportLayerClient transportLayer;

	ExceptionHandler exceptionHandler;

	RemoteComponentUi ui;

	OffsetProtocol.OffsetRegistry offsetRegistry = new OffsetProtocol.OffsetRegistry();

	MutationConflictResolution mutationConflictResolution;

	ClientEventDispatch clientEventDispatch = new ClientEventDispatch();

	RemoteComponentProtocol.Session session;

	String remotePath;

	ClientRpc(RemoteComponentUi ui) {
		this.ui = ui;
		session = ReflectiveSerializer.deserializeRpc(ClientUtils.wndString(
				RemoteComponentProtocolServer.ROMCOM_SERIALIZED_SESSION_KEY));
		remotePath = ClientUtils
				.wndString(RemoteComponentProtocolServer.ROMCOM_REMOTE_PATH);
		StringProtocol.Cache cacheFromLocalStorage = StringProtocol.Cache
				.fromLocalStorage(session.componentPath);
		transportLayer = new MessageTransportLayerClient(cacheFromLocalStorage,
				remotePath);
		transportLayer.registerInContext();
		transportLayer.session = session;
		exceptionHandler = new ExceptionHandler();
		mutationConflictResolution = new MutationConflictResolutionClient();
		transportLayer.topicMessageReceived.add(this::onMessageReceived);
		if (isDebugMetrics()) {
			new MetricsLogger().bind();
		}
	}

	boolean isDebugMetrics() {
		return session.properties
				.containsKey(RemoteComponentProtocol.FLAG_DEBUG_METRICS);
	}

	class MetricsLogger implements
			ProcessObserver<RemoteComponentProtocol.Message.AfterHandled> {
		@Override
		public void topicPublished(AfterHandled message) {
			if (message.message instanceof Mutations) {
				MessageHistory messageHistory = message.message.messageHistory;
				messageHistory.thisMessageTransportHistory = transportLayer
						.receiveChannel().getTransportHistory(message.message);
				RemoteObjectModelComponentClient
						.consoleLog(messageHistory.toString());
			}
		}
	}

	@Feature.Ref(Feature_Romcom_Impl._WindowState.class)
	void prepareMessage(Message message) {
		if (isDebugMetrics()) {
			message.creationDate = new Date();
		}
		if (message instanceof Startup) {
			((Startup) message).windowState = generateWindowState();
			((Startup) message).selectionRecord = generateSelectionMutation();
		} else if (message instanceof Message.PrependWindowState) {
			WindowStateUpdate windowStateUpdate = new WindowStateUpdate();
			/*
			 * mutations sends the selection delta itself (not prepended)
			 * 
			 * (FIMXE - why? ordering? probably, since mutation will require
			 * exec before selection. Probably WindowStateUpdate should come
			 * *after* mutations)
			 */
			if (!(message instanceof Mutations)) {
				windowStateUpdate.selectionRecord = generateSelectionMutation();
			}
			transportLayer.inPrepareMessagePhase = true;
			send(windowStateUpdate);
			transportLayer.inPrepareMessagePhase = false;
		} else if (message instanceof Message.WindowStateUpdate) {
			WindowStateUpdate windowStateUpdate = (WindowStateUpdate) message;
			windowStateUpdate.windowState = generateWindowState();
		}
	}

	SelectionRecord generateSelectionMutation() {
		SelectionRecord currentSelectionRecord = Document.get().getSelection()
				.getSelectionRecord();
		if (!Objects.equals(lastSelectionRecord, currentSelectionRecord)) {
			if (currentSelectionRecord != null) {
				Ax.out("Selection :: %s",
						currentSelectionRecord.toNodeString());
			}
			lastSelectionRecord = currentSelectionRecord;
		}
		return currentSelectionRecord;
	}

	WindowState generateWindowState() {
		WindowState windowState = new WindowStateGenerator(
				ui.offsetObservedElements, offsetRegistry).generate();
		return windowState;
	}

	void onMessageReceived(Message message) {
		try {
			if (!message.sync) {
				transportLayer
						.setHighestProcessingCounterpartId(message.messageId);
			}
			BeforeHandled beforeHandled = new Message.BeforeHandled(message);
			beforeHandled.publish();
			if (!beforeHandled.cancelled) {
				ProtocolMessageHandlerClient handler = Registry.impl(
						ProtocolMessageHandlerClient.class, message.getClass());
				handler.handle(message);
				new Message.AfterHandled(message).publish();
			}
			ui.onMessageProcessed(message);
		} catch (Throwable e) {
			RemoteObjectModelComponentClient.markWindowAsErrorState();
			ui.messageStateRouter.onMessageHandlingException(message, e);
			// FIXME - ask the context to log
			Ax.out("Exception handling message %s\n"
					+ "================\nSerialized form:\n%s", message, "??");
			e.printStackTrace();
		}
	}

	Request submitRequest0(RemoteComponentRequest request,
			BiConsumer<RemoteComponentRequest, Throwable> errorHandler,
			Topic<Request> calledSignal) {
		String payload = ReflectiveSerializer.serializeForRpc(request);
		String path = Window.Location.getPath();
		RequestBuilder builder = new RequestBuilder(RequestBuilder.POST, path);
		RequestCallback callback = new RequestCallback() {
			@Override
			public void onError(Request httpRequest, Throwable exception) {
				exceptionHandler.accept(request, exception);
				signalCalled(httpRequest);
			}

			@Override
			public void onResponseReceived(Request httpRequest,
					Response httpResponse) {
				if (httpResponse.getStatusCode() == 0
						|| httpResponse.getStatusCode() >= 400) {
					onError(httpRequest, new StatusCodeException(httpResponse));
					signalCalled(httpRequest);
					return;
				}
				exceptionHandler.onSuccessReceived();
				String text = httpResponse.getText();
				RemoteComponentResponse response = text.isEmpty() ? null
						: ReflectiveSerializer.deserializeRpc(text);
			}

			void signalCalled(Request httpRequest) {
				if (calledSignal != null) {
					calledSignal.publish(httpRequest);
				}
			}
		};
		try {
			return builder.sendRequest(payload, callback);
		} catch (Exception e) {
			throw new WrappedRuntimeException(e);
		}
	}

	List<MessageToken> getActiveMessages() {
		return transportLayer.sendChannel.snapshotActiveMessages();
	}

	void onEnvironmentInitComplete(EnvironmentInitComplete message) {
		ui.environmentSettings = message.environmentSettings;
		if (ui.environmentSettings.attachRpcDebugMethod) {
			transportLayer.attachRpcDebugMethod();
		}
	}
}
