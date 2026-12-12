package cc.alcina.framework.servlet.environment;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import javax.servlet.http.Cookie;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gwt.dom.client.AttachId;
import com.google.gwt.dom.client.AttachIdException;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.Document.RemoteType;
import com.google.gwt.dom.client.DocumentAttachId;
import com.google.gwt.dom.client.DocumentAttachId.InvokeProxy;
import com.google.gwt.dom.client.Element;
import com.google.gwt.dom.client.LocalDom;
import com.google.gwt.dom.client.NodeAttachId;
import com.google.gwt.dom.client.WindowState;
import com.google.gwt.dom.client.mutations.LocationMutation;
import com.google.gwt.dom.client.mutations.MutationRecord;
import com.google.gwt.dom.client.mutations.SelectionRecord;
import com.google.gwt.event.logical.shared.ValueChangeEvent;
import com.google.gwt.user.client.History;
import com.google.gwt.user.client.Window;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.context.LooseContext;
import cc.alcina.framework.common.client.logic.reflection.registry.EnvironmentRegistry;
import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.process.ProcessObserver;
import cc.alcina.framework.common.client.reflection.Reflections;
import cc.alcina.framework.common.client.service.DispatchRefProvider;
import cc.alcina.framework.common.client.util.Al;
import cc.alcina.framework.common.client.util.AsyncCallback;
import cc.alcina.framework.common.client.util.Ax;
import cc.alcina.framework.common.client.util.DatePair;
import cc.alcina.framework.common.client.util.FormatBuilder;
import cc.alcina.framework.common.client.util.TimeConstants;
import cc.alcina.framework.common.client.util.Timer;
import cc.alcina.framework.common.client.util.UrlComponentEncoder;
import cc.alcina.framework.entity.Configuration;
import cc.alcina.framework.entity.SEUtilities;
import cc.alcina.framework.entity.gwt.headless.GWTBridgeHeadless;
import cc.alcina.framework.entity.gwt.headless.SchedulerFrame;
import cc.alcina.framework.entity.util.TimerJvm;
import cc.alcina.framework.gwt.client.Client;
import cc.alcina.framework.gwt.client.dirndl.event.EventFrame;
import cc.alcina.framework.gwt.client.provider.ResourceLoader;
import cc.alcina.framework.gwt.client.util.EventCollator;
import cc.alcina.framework.gwt.client.util.Url;
import cc.alcina.framework.servlet.component.romcom.protocol.EventSystemMutation;
import cc.alcina.framework.servlet.component.romcom.protocol.MessageTransportLayer;
import cc.alcina.framework.servlet.component.romcom.protocol.MessageTransportLayer.MessageHistory;
import cc.alcina.framework.servlet.component.romcom.protocol.Mutations;
import cc.alcina.framework.servlet.component.romcom.protocol.Mutations.Resubmit;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.AfterHandled;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.BeforeHandled;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.DomEventMessage;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.EnvironmentInitComplete;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.ExceptionTransport;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.Invoke.JsResponseType;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.InvokeResponse;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.LoadResource;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.MessageCreated;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.ProcessingException;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.ResourceLoaded;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.ServerDebugProtocolRequest;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.ServerDebugProtocolResponse;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message.Startup;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Session;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteWindowState;
import cc.alcina.framework.servlet.component.romcom.protocol.StringProtocol;
import cc.alcina.framework.servlet.component.romcom.protocol.StringProtocol.Cache.Key;
import cc.alcina.framework.servlet.component.romcom.protocol.StringProtocol.CacheableStringProvider;
import cc.alcina.framework.servlet.component.romcom.server.RemoteComponentProtocolServer.MessageProcessingToken;
import cc.alcina.framework.servlet.component.romcom.server.RemoteComponentProtocolServer.RequestToken;
import cc.alcina.framework.servlet.servlet.HttpContext;

/*
 * Sync note - most methods will be called already synced on the environment
 * (since called downstream from a servlet call which looks up the environment
 * and syncs)
 *
 * An exception is the eventCollator action - it occurs on a timer thread so is
 * responsible for its own sync
 * 
 * Environment affecting code is not run on a single thread but it is (where
 * needed) synchronized. This will probably change to 'yes, single-threaded' -
 * on the ClientExecutionQueue loop/dispatch thread (update - yes, it's
 * single-threaded on the queue thread)
 * 
 * Other notes: dirndl event binding causes changes propagation to run in the
 * appropriate environment context via RemoteResolver
 * 
 * TODO - the syncing could (should) be simplified by only allowing
 * clientexecutionqueue to call runinclientframe (all messages run in the client
 * frame)
 * 
 * TOPICS Message loop and exception handling - see ClientExecutionQueue.loop
 * 
 * ------* ------* ------* ------* ------* ------
 * 
 * v2
 * 
 * Thread-safety - all external (non-Environment) access should go via the
 * Access object, which ensures thread-safety, mostly by dispatching on the ui
 * thread
 */
class Environment {
	static class TimerProvider implements Timer.Provider {
		static TimerJvm.Provider exEnvironmentDelegate = new TimerJvm.Provider();

		TimerProvider() {
		}

		@Override
		public Timer getTimer(Runnable runnable) {
			if (Environment.has()) {
				return Environment.get().scheduler.createTimer(runnable);
			} else {
				return exEnvironmentDelegate.getTimer(runnable);
			}
		}
	}

	/*
	 * FIXME - tricky - what to do with timeouts here - does this interact with
	 * keep-alives, environmentmanager
	 */
	class InvokeProxyImpl implements DocumentAttachId.InvokeProxy {
		class ResponseHandler {
			InvokeResponse response;

			AsyncCallback callback;

			CountDownLatch latch;

			ResponseHandler(AsyncCallback<?> callback) {
				this.callback = callback;
				if (callback == null) {
					latch = new CountDownLatch(1);
				}
			}

			void handle(InvokeResponse response) {
				this.response = response;
				if (callback != null) {
					if (response.exception == null) {
						callback.onSuccess(response.response);
					} else {
						callback.onFailure(response.exception.toException());
					}
				} else {
					latch.countDown();
				}
			}
		}

		int invokeCounter = 0;

		Map<Integer, ResponseHandler> responseHandlers = new LinkedHashMap<>();

		@Override
		public void invoke(NodeAttachId node, String methodName,
				List<Class> argumentTypes, List<?> arguments,
				List<InvokeProxy.Flag> flags, AsyncCallback<?> callback) {
			invoke0(node, methodName, argumentTypes, arguments, flags, null,
					callback);
		}

		/*
		 * Unsurprisingly similar to the GWT devmode message send/await
		 */
		@Override
		public <T> T invokeSync(NodeAttachId node, String methodName,
				List<Class> argumentTypes, List<?> arguments,
				List<InvokeProxy.Flag> flags) {
			/*
			 * Special sauce - the invoke0 will create a handler, the handler's
			 * latch will block until the response message returns from the
			 * client .
			 * 
			 * Synchronous! 2006 is back!
			 */
			ResponseHandler handler = invoke0(node, methodName, argumentTypes,
					arguments, flags, null, null);
			queue.flush();
			T result = awaitResponse(node, methodName, handler);
			return result;
		}

		@Override
		public <T> T invokeScript(Class clazz, String methodName,
				List<Class> argumentTypes, List<?> arguments) {
			String methodBody = new JsInvokeBuilder().build(clazz, methodName,
					argumentTypes, arguments);
			ResponseHandler handler = invoke0(null, null, null, null, List.of(),
					methodBody, null);
			// currently non-sync
			return null;
		}

		@Override
		public void onWindowState(WindowState windowState) {
			throw new UnsupportedOperationException(
					"Unimplemented method 'onWindowState'");
		}

		<T> T awaitResponse(NodeAttachId node, String methodName,
				ResponseHandler handler) {
			boolean timedOut = false;
			boolean hadTimeOut = false;
			long start = System.currentTimeMillis();
			if (invokeSyncPermitted.notBlank()
					&& !methodName.matches(invokeSyncPermitted.get())) {
				throw new IllegalStateException(Ax.format(
						"Invokesync not permitted: node - %s :: method - %s",
						node.toString(), methodName));
			}
			do {
				try {
					boolean devmode = session.url.contains("gwt.l");
					timedOut = !handler.latch.await(devmode ? 10 : 1,
							TimeUnit.SECONDS);
				} catch (Exception e) {
					Ax.simpleExceptionOut(e);
				}
				if (timedOut) {
					if (queue.hasPageHideEvent()) {
						access().end("pagehide during invokesync");
						throw new InvokeException.PageHide(
								"pagehide during invokesync");
					}
					hadTimeOut = true;
					Ax.out("invokesync - [retry]");
				}
			} while (timedOut && !queue.finished
					&& TimeConstants.within(start,
							invokeSyncTimeoutSecs.intValue()
									* TimeConstants.ONE_SECOND_MS));
			if (timedOut) {
				throw new InvokeException("Timed out");
			} else {
				if (hadTimeOut) {
					Ax.out("invokesync - [retry.success]");
				}
				if (handler.response.exception == null) {
					return (T) handler.response.response;
				} else {
					Class<? extends Throwable> exceptionType = Reflections
							.forName(handler.response.exception.className);
					if (Reflections.isAssignableFrom(AttachIdException.class,
							exceptionType)) {
						throw (AttachIdException) Reflections
								.newInstance(exceptionType);
					} else {
						String context = Ax.format(
								"invoke-remote - node %s - method %s",
								node.node(), methodName);
						throw new InvokeException(context,
								handler.response.exception);
					}
				}
			}
		}

		ResponseHandler invoke0(NodeAttachId node, String methodName,
				List<Class> argumentTypes, List<?> arguments, List<Flag> flags,
				String javascript, AsyncCallback<?> callback) {
			// check this is valid
			if (node != null && AttachId.forNode(node.node()).id == 0) {
				if (callback != null) {
					throw new IllegalStateException(Ax.format(
							"node %s is detached, cannot be remote-invoked",
							node.node().getNodeName()));
				} else {
					// WIP - romcom
					return new ResponseHandler(callback);
				}
			}
			// always emit mutations before proxy invoke
			access().flush();
			ResponseHandler handler = new ResponseHandler(callback);
			Message.Invoke invoke = new Message.Invoke();
			invoke.path = node == null ? null : AttachId.forNode(node.node());
			invoke.targetName = node == null ? null : node.getNodeName();
			invoke.id = ++invokeCounter;
			invoke.methodName = methodName;
			invoke.argumentTypes = argumentTypes == null ? List.of()
					: argumentTypes;
			invoke.arguments = arguments == null ? List.of() : arguments;
			invoke.flags = flags == null ? List.of() : flags;
			invoke.sync = callback == null;
			if (javascript != null) {
				invoke.javascript = javascript;
				invoke.jsResponseType = JsResponseType._void;
			}
			responseHandlers.put(invoke.id, handler);
			queue.sendToClient(invoke);
			return handler;
		}

		void onInvokeResponse(InvokeResponse response) {
			ResponseHandler handler = responseHandlers.remove(response.id);
			handler.handle(response);
		}
	}

	static class InvokeException extends RuntimeException {
		static class PageHide extends InvokeException {
			PageHide(String message) {
				super(message);
			}
		}

		InvokeException(String context, ExceptionTransport exception) {
			super(Ax.format("%s\n======================\n%s", context,
					exception.toExceptionString()));
		}

		InvokeException(String message) {
			super(message);
		}
	}

	class MutationProxyImpl implements DocumentAttachId.MutationProxy {
		@Override
		public void onLocationMutation(LocationMutation locationMutation) {
			runWithMutations(
					() -> mutations.locationMutation = locationMutation);
		}

		@Override
		public void onMutation(MutationRecord mutationRecord) {
			runWithMutations(() -> {
				mutations.addDomMutation(mutationRecord);
			});
		}

		@Override
		public void onSinkBitlessEvent(AttachId from, String eventTypeName) {
			addEventMutation(new EventSystemMutation(from, eventTypeName));
		}

		@Override
		public void onSinkEvents(AttachId from, int eventBits) {
			addEventMutation(new EventSystemMutation(from, eventBits));
		}

		// run the runnable in a mutation-processing context
		void runWithMutations(Runnable runnable) {
			if (mutations == null) {
				mutations = new Mutations();
			}
			// if there's leakage of singletons, the mutationRecord may be
			// firing in the wrong environment's context
			if (Environment.get() != Environment.this) {
				throw new IllegalStateException(Ax.format(
						"Emitting a mutation in an invalid environment context. "
								+ "This is possibly caused by singleton leakage (a missing @Registration.EnvironmentSingleton) - mutation env: %s - context env: %s ",
						Environment.get(), Environment.this));
			}
			runnable.run();
			eventCollator.eventOccurred();
		}

		void addEventMutation(EventSystemMutation eventSystemMutation) {
			runWithMutations(() -> {
				Element elem = (Element) eventSystemMutation.nodeId.node();
				mutations.eventSystemMutations.add(eventSystemMutation);
			});
		}

		void emitStringProtocolInvalidation(Key key) {
			runWithMutations(() -> {
				mutations.ensureStringProtocolDelta().remove.add(key);
			});
		}
	}

	class Noop implements Runnable {
		@Override
		public void run() {
			// used to trigger a timed schedule event within the main event pump
			// loop
		}
	}

	class CommandExecutorImpl implements SchedulerFrame.CommandExecutor {
		@Override
		public void execute(SchedulerFrame.Task task) {
			queue.invoke(task::executeCommand);
		}
	}

	/*
	 * Access *from* the execution thread (so DOM etc access permitted)
	 */
	class ClientExecutionThreadAccess {
		void beforeEnterContext() {
			ui.onBeforeEnterContext();
		}

		void enterContext() {
			Environment.this.enterContext();
			ui.onEnterContext();
		}

		void enterIteration() {
			Environment.this.enterIteration();
		}

		void exitIteration() {
			Environment.this.exitIteration();
		}

		void exitContext() {
			ui.onExitContext();
			Environment.this.exitContext();
		}

		void enter(Runnable runnable) {
			Environment.this.enter(runnable);
		}
	}

	/*
	 * Provides thread-safe access to the Environment. Don't directly access the
	 * Environment
	 */
	class Access {
		Access() {
		}

		public void handleRequest(RequestToken token) {
			queue.transportLayer.onReceivedToken(token);
		}

		String getConnectedClientUid() {
			return connectedClientUid;
		}

		void setNonInteractionTimeout(long nonInteractionTimeout) {
			Environment.this.nonInteractionTimeout.set(nonInteractionTimeout);
		}

		Session getSession() {
			return session;
		}

		void dispatchToClient(Message message) {
			queue.sendToClient(message);
		}

		void applyLocationMutation(LocationMutation locationMutation,
				boolean startup) {
			queue.invoke(() -> {
				if (startup) {
					Window.Location.init(locationMutation.protocol,
							locationMutation.host, locationMutation.port,
							locationMutation.path, locationMutation.queryString,
							locationMutation.href, locationMutation.origin);
					Window.Navigator.init(
							locationMutation.navigator.appCodeName,
							locationMutation.navigator.appName,
							locationMutation.navigator.appVersion,
							locationMutation.navigator.platform,
							locationMutation.navigator.userAgent,
							locationMutation.navigator.cookieEnabled);
				}
				String token = null;
				if (ui.isHistoryPushState()) {
					token = locationMutation.path.startsWith("/")
							? locationMutation.path.substring(1)
							: locationMutation.path;
					if (Ax.notBlank(locationMutation.queryString)) {
						token += locationMutation.queryString;
					}
				} else {
					token = locationMutation.hash.startsWith("#")
							? locationMutation.hash.substring(1)
							: locationMutation.hash;
				}
				String decoded = UrlComponentEncoder.get().decode(token);
				/*
				 * actually - no
				 */
				decoded = token;
				Ax.logEvent("Navigate %s:: -> %s", startup ? "(startup) " : "",
						decoded);
				History.newItem(decoded, !startup);
			});
		}

		void end(String reason) {
			logger.info("Stopping env [{}] :: {}", reason, session.id);
			EnvironmentManager.get().deregister(Environment.this);
			if (queue.finished) {
				access().invoke(() -> ui.end());
			}
			queue.stop();
		}

		/*
		 * Not queued. These are just offsets
		 */
		void applyWindowState(WindowState eventContext) {
			if (document == null || document.attachIdRemote() == null) {
				// this is off-thread, so may be early
				return;
			}
			document.attachIdRemote().onRemoteUiContextReceived(eventContext);
		}

		void applyDomMutations(List<MutationRecord> mutations) {
			if (mutations.isEmpty()) {
				return;
			}
			// Ax.out("-------==========--------\n");
			// Ax.sysLogHigh("mutations");
			// Ax.out(mutations);
			// Ax.out("\n-------==========--------\n");
			queue.invoke(() -> {
				LocalDom.attachIdRepresentations().applyMutations(mutations,
						false);
				// // FIXME - measure (this shouldn't be required)
				Document.get().domDocument.invalidateLocations();
			});
		}

		/*
		 * Called from off the CEQT
		 */
		void onInvokeResponse(InvokeResponse response) {
			Runnable runnable = () -> invokeProxy.onInvokeResponse(response);
			if (response.sync) {
				/*
				 * This will cause the response value to be applied to the
				 * handler, and the handler's latch unlocked (so the client
				 * execution thread will continue)
				 */
				runnable.run();
			} else {
				queue.invoke(runnable);
			}
		}

		void startup(MessageProcessingToken token, Startup message) {
			Preconditions.checkState(
					Objects.equals(session.id, Environment.this.session.id));
			Runnable startupRunnable = () -> Environment.this.startup(token,
					message);
			queue.start();
			queue.invoke(startupRunnable);
		}

		/**
		 * Executes the runnable within the environment's context. Called from
		 * outside the queuing system (so simply add to the execution queue)
		 * 
		 * Note that probably the queue should wrap the runnable (rather than
		 * here)
		 */
		void invoke(Runnable runnable) {
			queue.invoke(runnable::run);
		}

		RemoteUi getUi() {
			return ui;
		}

		String getUid() {
			return uid;
		}

		// currently only called by app reload - which makes sense, flush final
		// messages ('reloading') before reload
		void flush() {
			invoke(Environment.this::emitMutations);
		}

		String getSessionPath() {
			Url url = Url.parse(session.url);
			return url.queryParameters.get("path");
		}

		Date getLastPacketsReceived() {
			return queue.transportLayer.getLastEnvelopeReceived();
		}

		AtomicLong getNonInteractionTimeout() {
			return nonInteractionTimeout;
		}

		void onDomEventMessage(DomEventMessage message) {
			queue.invoke(() -> {
				message.events.forEach(eventData -> LocalDom
						.attachIdRepresentations().applyEvent(eventData));
			});
		}

		void onClientProcessingException(ProcessingException message) {
			Ax.sysLogHigh("Client processing exception: %s",
					message.exceptionClassName);
			if (ui.isNotifyException(message)) {
				logger.warn("Exception body: \n{}", message.exceptionMessage);
				queue.invoke(() -> {
					Window.alert(Ax.blankTo(message.exceptionMessage,
							message.exceptionClassName));
				});
			}
		}

		void dispatchDebugRomcomProcessingException() {
			Message.ProcessingException processingException = new Message.ProcessingException();
			processingException.exceptionMessage = "Triggering (dev/debug) exception";
			queue.sendToClient(processingException);
		}

		/*
		 * FIXME - at the moment this is applied queued, unlike other
		 * windowstate (offset etc) data.
		 * 
		 * Since the romcom server -can- modify selection, but can't modify
		 * offsets, that's probably the right choice. Documentation would be
		 * useful here.
		 */
		void applySelectionRecord(SelectionRecord selectionRecord) {
			if (selectionRecord == null) {
				return;
			}
			queue.invoke(() -> {
				document.attachIdRemote()
						.onSelectionMutationReceived(selectionRecord);
			});
		}

		void emitServerDebugProtocolResponse(
				ServerDebugProtocolRequest message) {
			Environment.this.emitServerDebugProtocolResponse(message);
		}

		boolean isSendFullExceptionMessage() {
			return ui.isSendFullExceptionMessage();
		}

		boolean hasPendingMutations() {
			return mutations != null && mutations.domMutations.size() > 0;
		}

		void setClientState(StringProtocol.State clientState) {
			StringProtocol.Cache serverCache = MessageTransportLayer.get()
					.getStringProtocolCache();
			serverCache.clientState = clientState;
			clientState.metadataEntries.forEach(entry -> {
				if (serverCache.isInvalid(entry)) {
					mutationProxy.emitStringProtocolInvalidation(entry.key);
				}
			});
		}

		/*
		 * Threading - guaranteed on client thread
		 */
		Cookie[] getCookies() {
			return queue.transportLayer.getCookies();
		}

		void onLoadResource(LoadResource message) {
			queue.invoke(() -> resourceLoader.onLoadResource(message));
		}

		public void onResourceLoaded(ResourceLoaded message) {
			queue.invoke(() -> resourceLoader.onResourceLoaded(message));
		}

		/**
		 * <p>
		 * Note that the returned context request/response won't be released
		 * during execution
		 * 
		 * <p>
		 * This is called by a handler - but doesn't require that the call be on
		 * the execution queue (although it is) - hence no wrapping in queue()
		 * 
		 * @return
		 */
		public HttpContext getActiveHttpContext() {
			return queue.transportLayer.getActiveHttpContext();
		}
	}

	class DispatchRefProviderImpl extends DispatchRefProvider {
		@Override
		public Consumer<Runnable> getDispatch() {
			return access()::invoke;
		}
	}

	class ResubmitObserver implements ProcessObserver<Mutations.Resubmit> {
		@Override
		public void topicPublished(Resubmit message) {
			mutationProxy.runWithMutations(() -> {
				mutations.resubmit(message.mutations);
			});
		}
	}

	static Configuration.Key invokeSyncTimeoutSecs = Configuration
			.key("invokeSyncTimeoutSecs");

	/**
	 * if set, a regex listing the permitted sync methods
	 */
	static Configuration.Key invokeSyncPermitted = Configuration
			.key("invokeSyncPermitted");

	static final transient String CONTEXT_ENVIRONMENT = Environment.class
			.getName() + ".CONTEXT_ENVIRONMENT";

	static Environment get() {
		return LooseContext.get(Environment.CONTEXT_ENVIRONMENT);
	}

	static boolean has() {
		return LooseContext.has(Environment.CONTEXT_ENVIRONMENT);
	}

	/*
	 * Sent by the client to mark which environment it's communicating with.
	 * This allows the client to switch environments after say a dev rebuild
	 * (equal id/auth, unequal uid will force a refresh)
	 */
	private final String uid;

	private final RemoteUi ui;

	private ClientExecutionQueue queue;

	/*
	 * The uid of the most recent client to send a startup packet. All others
	 * will receive a 'reload' message on rpc calls
	 */
	private String connectedClientUid;

	private Logger logger = LoggerFactory.getLogger(getClass());

	private Document document;

	private MutationProxyImpl mutationProxy = new MutationProxyImpl();

	private InvokeProxyImpl invokeProxy = new InvokeProxyImpl();

	private Mutations mutations = null;

	// FIXME - romcom - use an event pump rather than a timer
	private EventCollator<Object> eventCollator;

	private Client client;

	private History history;

	private Window.Location location;

	private Window.Navigator navigator;

	private Window.Resources windowResources;

	private EventFrame eventFrame;

	private final Session session;

	private SchedulerFrame scheduler;

	private EnvironmentRegistry environmentRegistry;

	private AtomicLong nonInteractionTimeout = new AtomicLong();

	private Access access;

	private ClientExecutionThreadAccess clientExecutionThreadAccess;

	MutationConflictResolutionServer mutationConflictResolution;

	private ResourceLoaderRomcom resourceLoader;

	Environment(RemoteUi ui, Session session) {
		this.ui = ui;
		this.session = session;
		this.uid = SEUtilities.generatePrettyUuid();
		this.eventCollator = new EventCollator<Object>(5,
				this::flushNonClientMutations);
		this.access = new Access();
		this.clientExecutionThreadAccess = new ClientExecutionThreadAccess();
		queue = new ClientExecutionQueue(this);
	}

	@Override
	public String toString() {
		return Ax.format("env::%s [%s/%s]", uid, session.id, session.auth);
	}

	public String getContextPath() {
		return ui.getRemoteComponent().getPath();
	}

	void flushNonClientMutations() {
		access().invoke(() -> {
			emitMutations();
			access().flush();
		});
	}

	ClientExecutionThreadAccess fromClientExecutionThreadAccess() {
		return clientExecutionThreadAccess;
	}

	void exitIteration() {
		ui.onExitIteration();
	}

	void enterIteration() {
		ui.onEnterIteration();
	}

	Access access() {
		return access;
	}

	void emitMutations() {
		SelectionRecord pendingSelectionMutation = Document.get()
				.attachIdRemote().getPendingSelectionMutationAndClear();
		if (mutations == null && pendingSelectionMutation != null) {
			mutations = new Mutations();
		}
		if (mutations != null) {
			Document.get().attachIdRemote().flushSinkEventsQueue();
			mutations.selectionMutation = pendingSelectionMutation;
			Set<StringProtocol.Cache.Entry> cacheEntriesEmitted = MessageTransportLayer
					.get().getStringProtocolCache()
					.dehydrateMutations(mutations);
			cacheEntriesEmitted
					.forEach(mutations.ensureStringProtocolDelta().add::add);
			queue.sendToClient(mutations);
			mutations = null;
		}
	}

	Class<? extends CacheableStringProvider> getCacheableStringProviderClass() {
		return ui.getCacheableStringProviderClass();
	}

	private void emitServerDebugProtocolResponse(
			ServerDebugProtocolRequest message) {
		logger.info("Client requested protocol dump -- client state:\n{}",
				message.clientState);
		FormatBuilder format = new FormatBuilder();
		format.line("Server execution/transport state");
		format.dashedLine();
		format.line("execution thread:");
		Thread thread = queue.executionThread;
		format.line(SEUtilities.dumpStackTrace(thread));
		format.dashedLine();
		format.line("transport:");
		format.line(queue.transportLayer.toStateDebugString());
		ServerDebugProtocolResponse responseMessage = new ServerDebugProtocolResponse();
		responseMessage.serverState = format.toString();
		logger.info("Server protocol response state:\n{}",
				responseMessage.serverState);
		queue.sendToClient(responseMessage);
		queue.flush();
	}

	class MessageCreationObserver
			implements ProcessObserver<Message.MessageCreated> {
		@Override
		public void topicPublished(MessageCreated messageCreated) {
			if (!EnvironmentManager.debugRomcomMetrics.is()) {
				return;
			}
			// check romcom thread
			MessageHistory messageHistory = new MessageHistory();
			Message message = messageCreated.message;
			message.creationDate = new Date();
			message.messageHistory = messageHistory;
			messageHistory.thisMessage = message;
			messageHistory.originatingMessage = queue.activeClientMessage;
			messageHistory.originatingMessageTransportHistory = queue.transportLayer
					.receiveChannel()
					.getTransportHistory(queue.activeClientMessage);
		}
	}

	private void enterContext() {
		LooseContext.set(CONTEXT_ENVIRONMENT, this);
		environmentRegistry = new EnvironmentRegistry();
		EnvironmentRegistry.enter(environmentRegistry);
		queue.transportLayer.registerInContext();
		mutationConflictResolution = new MutationConflictResolutionServer();
		new MessageCreationObserver().bind();
		startMetricObservers();
		// the order - location, history, client, document - is necessary
		location = Window.Location.contextProvider.createFrame(null);
		navigator = Window.Navigator.contextProvider.createFrame(null);
		GWTBridgeHeadless.HistoryImplHeadless.CONTEXT_PUSH_STATE
				.set(ui.isHistoryPushState());
		history = History.contextProvider.createFrame(null);
		windowResources = Window.Resources.contextProvider.createFrame(null);
		eventFrame = EventFrame.contextProvider.createFrame(null);
		History.addValueChangeHandler(this::onHistoryChange);
		client = Client.contextProvider.createFrame(ui);
		client.getPlaceController();
		GWTBridgeHeadless.inClient.set(true);
		Al.CONTEXT_CLIENT.setTrue();
		client.setupPlaceMapping();
		client.setupActivityManager();
		scheduler = SchedulerFrame.contextProvider.createFrame(null);
		scheduler.commandExecutor = new CommandExecutorImpl();
		document = Document.contextProvider.createFrame(RemoteType.REF_ID);
		document.createDocumentElement("<html/>", true, true);
		document.implAccess().attachIdRemote().mutationProxy = mutationProxy;
		RemoteWindowState remoteWindowState = new RemoteWindowState(
				invokeProxy);
		document.implAccess().attachIdRemote()
				.registerInvokeProxy(remoteWindowState);
		LocalDom.initalizeDetachedSync();
		// FIXME - locationcontext3 - remove
		document.domDocument.asLocation();
		EnvironmentRegistry.enter(environmentRegistry);
		Client.contextProvider.registerFrame(client);
		History.contextProvider.registerFrame(history);
		Window.Location.contextProvider.registerFrame(location);
		Window.Navigator.contextProvider.registerFrame(navigator);
		Window.Resources.contextProvider.registerFrame(windowResources);
		SchedulerFrame.contextProvider.registerFrame(scheduler);
		EventFrame.contextProvider.registerFrame(eventFrame);
		Document.contextProvider.registerFrame(document);
		Document.get().onDocumentEventSystemInit();
		DispatchRefProvider.context.set(new DispatchRefProviderImpl());
		Registry.register().singleton(Client.RenderState.RomcomImpl.class,
				queue.renderStateImpl);
		resourceLoader = new ResourceLoaderRomcom(this);
		Registry.register().singleton(ResourceLoader.RomcomImpl.class,
				resourceLoader);
	}

	void startMetricObservers() {
		if (EnvironmentManager.debugRomcomMetrics.is()) {
			new HandlerStartedMetricObserver().bind();
			new HandlerEndedMetricObserver().bind();
		}
	}

	class HandlerStartedMetricObserver implements
			ProcessObserver<RemoteComponentProtocol.Message.BeforeHandled> {
		@Override
		public void topicPublished(BeforeHandled message) {
			message.message.handlerStarted = new Date();
		}
	}

	class HandlerEndedMetricObserver implements
			ProcessObserver<RemoteComponentProtocol.Message.AfterHandled> {
		@Override
		public void topicPublished(AfterHandled message) {
			MessageHistory messageHistory = message.message.messageHistory;
			Date published = messageHistory.originatingMessageTransportHistory.published;
			DatePair sendTraces = new DatePair(published, new Date());
			messageHistory.executionQueueStates = queue.processSnapshot
					.getQueueStates(sendTraces);
			if (messageHistory.executionQueueStates.size() > 1) {
				/*
				 * revisit
				 */
			}
		}
	}

	private void exitContext() {
		GWTBridgeHeadless.inClient.set(false);
	}

	private void validateSession(RemoteComponentProtocol.Session session,
			boolean validateClientInstanceUid) throws Exception {
		if (!Objects.equals(session.auth, session.auth)) {
			throw new RemoteComponentProtocol.InvalidAuthenticationException();
		}
		connectedClientUid = session.id;
		if (validateClientInstanceUid) {
			// FIXME - romcom - throw various exceptions if expired etc - see
			// package javadoc
			// if (!Objects.equals(session.clientInstanceUid,
			// connectedClientUid)) {
			// if (connectedClientUid == null) {
			// logger.warn(
			// "Call against new (dev) server with no connected client : {}",
			// session.clientInstanceUid);
			// } else {
			// logger.warn("Expired client (tab) : {}",
			// session.clientInstanceUid);
			// }
			// throw new InvalidClientUidException();
			// }
		}
	}

	private void initialiseSettings(String settings) {
		ui.initialiseSettings(settings);
	}

	private void startClient() {
		EnvironmentInitComplete environmentInitComplete = new EnvironmentInitComplete();
		ui.customizeEnvironmentSettings(
				environmentInitComplete.environmentSettings);
		access.dispatchToClient(environmentInitComplete);
		/*
		 * will cause mutations event (the initial render) to be queued in the
		 * queue.toClientQueue
		 */
		ui.init();
		ui.render();
		ui.addLifecycleHandlers();
	}

	/*
	 * Corresponds to com.google.gwt.core.client.impl.Impl.entry0(Object
	 * jsFunction, Object thisObj, Object args)
	 */
	private void enter(Runnable runnable) {
		try {
			ui.onEnterIteration();
			try {
				queue.runCatchLoopException(() -> scheduler.pump(true));
				runnable.run();
			} finally {
				queue.runCatchLoopException(() -> scheduler.pump(false));
				/**
				 * If there are future timer events, this will queue a
				 * noop-runnable (which will flush the scheduler) at the
				 * earliest event
				 */
				scheduler.scheduleNextEntry(() -> access().invoke(new Noop()));
			}
		} catch (RuntimeException e) {
			e.printStackTrace();
			// TODO - allow exception catch (uncaught exception handler) here
			throw e;
		} finally {
			ui.onExitIteration();
		}
	}

	private void onHistoryChange(ValueChangeEvent<String> event) {
		mutationProxy
				.onLocationMutation(Mutations.ofLocation().locationMutation);
	}

	private void startup(MessageProcessingToken token, Startup message) {
		/*
		 * these must occur before Client init (since things like
		 * Window.Navigator.getPlatform are required for client init)
		 */
		History.setEnabled(false);
		access().applyDomMutations(message.domMutations);
		access().applyLocationMutation(message.locationMutation, true);
		access().applyWindowState(message.windowState);
		access().applySelectionRecord(message.selectionRecord);
		access().setClientState(message.stringMetadata);
		initialiseSettings(message.settings);
		startClient();
		History.setEnabled(true);
		History.fireCurrentHistoryState();
	}
}
