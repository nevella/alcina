package cc.alcina.framework.servlet.flight;

import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.WrappedRuntimeException;
import cc.alcina.framework.common.client.flight.FlightEvent;
import cc.alcina.framework.common.client.flight.replay.ReplayStream;
import cc.alcina.framework.common.client.serializer.ReflectiveSerializer;
import cc.alcina.framework.entity.Io;
import cc.alcina.framework.entity.SEUtilities;
import cc.alcina.framework.entity.util.ZipUtil;

public class FlightEventStreamProviderZip {
	public List<FlightEvent> events;

	String eventZipUri;

	Function<String, String> serializationRefactoringHandler;

	public FlightEventStreamProviderZip(String eventZipUri,
			Function<String, String> serializationRefactoringHandler) {
		this.eventZipUri = eventZipUri;
		this.serializationRefactoringHandler = serializationRefactoringHandler;
	}

	public ReplayStream getReplayStream() {
		File outputFolder = null;
		try {
			{
				// unzip events
				Preconditions.checkState(eventZipUri.endsWith(".zip"));
				outputFolder = File.createTempFile("unzip", "zip");
				SEUtilities.deleteDirectory(outputFolder, false);
				outputFolder.mkdirs();
				InputStream inputStream = new URI(eventZipUri).toURL()
						.openStream();
				ZipUtil.unzip(outputFolder, inputStream);
			}
			{
				// compute event stream
				events = (List) SEUtilities
						.listFilesRecursive(outputFolder.getPath(), null)
						.stream().filter(f -> f.isFile())
						.map(f -> Io.read().file(f).asString())
						.map(this::trackRefactoring)
						.<FlightEvent> map(ReflectiveSerializer::deserialize)
						.sorted().collect(Collectors.toList());
				return new ReplayStream(events);
			}
		} catch (Exception e) {
			throw WrappedRuntimeException.wrap(e);
		} finally {
			SEUtilities.deleteDirectory(outputFolder, false);
		}
	}

	String trackRefactoring(String serialized) {
		return serializationRefactoringHandler.apply(serialized);
	}
}
