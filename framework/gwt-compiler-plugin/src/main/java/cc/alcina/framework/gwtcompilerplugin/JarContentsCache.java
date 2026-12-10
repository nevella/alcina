package cc.alcina.framework.gwtcompilerplugin;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.apache.maven.plugin.logging.Log;

/*
 * Note - this is a total hack - it should either get some consistent sha1
 * (unzipped file contents sorted by path, say) - or better yet, fix the
 * upstream jar changes
 * 
 * #fixme #alcina #maven
 */
class JarContentsCache {
	static String toHex(byte[] data) {
		StringBuffer buf = new StringBuffer();
		for (int i = 0; i < data.length; i++) {
			int halfbyte = (data[i] >>> 4) & 0x0F;
			int two_halfs = 0;
			do {
				if ((0 <= halfbyte) && (halfbyte <= 9))
					buf.append((char) ('0' + halfbyte));
				else
					buf.append((char) ('a' + (halfbyte - 10)));
				halfbyte = data[i] & 0x0F;
			} while (two_halfs++ < 1);
		}
		return buf.toString();
	}

	File cacheFile;

	Map<String, String> pathLength = new LinkedHashMap<>();

	JarContentsCache(String projectBuildDir) {
		String cachePath = String.format("%s/%s", projectBuildDir,
				"JarContentsCache.txt");
		cacheFile = new File(cachePath);
		deserialize();
	}

	void persist() {
		String serialized = pathLength.entrySet().stream()
				.map(e -> String.format("%s\n%s", e.getKey(), e.getValue()))
				.collect(Collectors.joining("\n"));
		try {
			cacheFile.getParentFile().mkdirs();
			Files.writeString(cacheFile.toPath(), serialized,
					StandardCharsets.UTF_8);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	void deserialize() {
		if (cacheFile.exists()) {
			try {
				List<String> lines = Files.readAllLines(cacheFile.toPath());
				for (int idx = 0; idx < lines.size(); idx += 2) {
					pathLength.put(lines.get(idx), lines.get(idx + 1));
				}
			} catch (Exception e) {
				e.printStackTrace();
			}
		}
	}

	boolean isStale(Log log, File sourceFile) {
		try {
			String cachedLength = pathLength.get(sourceFile.getPath());
			String currentLength = String.valueOf(sourceFile.length());
			pathLength.put(sourceFile.getPath(), currentLength);
			boolean stale = !Objects.equals(cachedLength, currentLength);
			if (stale) {
				log.debug(String.format("Stale length - %s :: %s -> %s",
						sourceFile, cachedLength, currentLength));
			}
			return stale;
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
