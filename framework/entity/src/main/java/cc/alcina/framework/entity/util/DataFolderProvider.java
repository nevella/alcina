package cc.alcina.framework.entity.util;

import java.io.File;
import java.util.Arrays;
import java.util.stream.Collectors;

import cc.alcina.framework.common.client.Preconditions;
import cc.alcina.framework.common.client.logic.reflection.registry.Registry;
import cc.alcina.framework.common.client.util.Ax;

//
// No registry annotation, register manually in
// AppLifecycleServlet.initBootstrapRegistry
public abstract class DataFolderProvider {
	public static DataFolderProvider get() {
		return Registry.impl(DataFolderProvider.class);
	}

	public File getChildFile(String... childFileParts) {
		String childPath = Arrays.stream(childFileParts)
				.collect(Collectors.joining("/"));
		File child = FileUtils.child(getDataFolder(), childPath);
		child.getParentFile().mkdirs();
		return child;
	}

	public File getClassDataFile(Object instance) {
		// call with an instance, not its class
		Preconditions.checkState(instance.getClass() != Class.class);
		File childFile = getChildFile(Ax.format("class-data-file/%s.dat",
				instance.getClass().getCanonicalName()));
		childFile.getParentFile().mkdirs();
		return childFile;
	}

	public DataFolderProvider() {
		getDataFolder().mkdirs();
	}

	public abstract File getDataFolder();

	public File getSubFolder(String folderName) {
		File childFile = getChildFile(folderName);
		childFile.mkdirs();
		return childFile;
	}

	public File getSubFolderFile(String subFolderName, String fileName) {
		File subFolder = getSubFolder(subFolderName);
		return FileUtils.child(subFolder, fileName);
	}
}
