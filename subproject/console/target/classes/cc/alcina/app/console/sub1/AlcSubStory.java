package cc.alcina.app.console.sub1;

import cc.alcina.app.console.AlcinaDevConsoleRunnable;
import cc.alcina.framework.dev.webdriver.story.WdContextPart;
import cc.alcina.framework.gwt.client.story.StoryTeller;
import cc.alcina.framework.gwt.client.story.StoryTellerPeer;
import cc.alcina.framework.story.cc.alcina.framework.dev.console.console.Story_Console;
import cc.alcina.framework.story.cc.alcina.framework.servlet.component.traversal.Story_TraversalBrowser;

public class AlcSubStory extends AlcinaDevConsoleRunnable {
	@Override
	public void run() throws Exception {
		Story_TraversalBrowser story = new Story_TraversalBrowser();
		StoryTellerPeer peer = new PeerImpl();
		StoryTeller teller = new StoryTeller(peer);
		teller.tell(story);
	}

	static class PeerImpl extends StoryTellerPeer {
		@Override
		public void init(StoryTeller storyTeller) {
			super.init(storyTeller);
			WdContextPart wdContextPart = new WdContextPart();
			wdContextPart.shouldFocusTabAtEnd = true;
			addPart(WdContextPart.class, wdContextPart);
			storyTeller.setAttribute(
					Story_Console.Attribute.ConsoleShouldRestart.class, true);
		}
	}
}
