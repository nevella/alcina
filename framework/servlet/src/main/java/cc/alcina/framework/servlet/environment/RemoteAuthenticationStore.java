package cc.alcina.framework.servlet.environment;

import cc.alcina.framework.common.client.meta.Feature;
import cc.alcina.framework.servlet.component.romcom.Feature_Romcom_Impl;
import cc.alcina.framework.servlet.component.romcom.protocol.RemoteComponentProtocol.Message;
import cc.alcina.framework.servlet.servlet.AuthenticationTokenStore;

/**
 * Provides a way for romcom threads (not directly associated with an
 * HttpServletResponse) to send auth cookie deltas to the browser
 */
@Feature.Ref(Feature_Romcom_Impl._Authentication.class)
class RemoteAuthenticationStore implements AuthenticationTokenStore {
	Environment environment;

	AuthenticationTokenStore delegate;

	RemoteAuthenticationStore(Environment environment) {
		this.environment = environment;
	}

	public void addHeader(String name, String value) {
		delegate.addHeader(name, value);
	}

	public String getCookieValue(String cookieName) {
		return delegate.getCookieValue(cookieName);
	}

	public String getHeaderValue(String headerName) {
		return delegate.getHeaderValue(headerName);
	}

	public String getReferrer() {
		return delegate.getReferrer();
	}

	public String getRemoteAddress() {
		return delegate.getRemoteAddress();
	}

	public String getUrl() {
		return delegate.getUrl();
	}

	public String getUserAgent() {
		return delegate.getUserAgent();
	}

	@Override
	public void ensureActiveContext() {
		/*
		 * #fixme #alcina - the original delegate is created during the rc.html
		 * GET - wheras this will be called during the subsequent POST. This
		 * (below) is correct - but doc please
		 */
		this.delegate = environment.access().getActiveHttpContext();
	}

	@Override
	public void setCookieValue(String name, String value) {
		environment.access()
				.dispatchToClient(new Message.SetCookieServerSide(name, value));
	}
}
