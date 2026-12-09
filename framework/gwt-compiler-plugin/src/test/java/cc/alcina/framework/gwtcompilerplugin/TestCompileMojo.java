package cc.alcina.framework.gwtcompilerplugin;

import java.io.File;

import org.apache.maven.model.Build;
import org.apache.maven.project.MavenProject;

/**
 * Imperatively tests the CompileMojo with mock injection classes
 */
public class TestCompileMojo {
	public void run() throws Exception {
		CompileMojo compileMojo = new CompileMojo();
		File webappDir = new File("/tmp/alcina/TestCompileMojo/webapp");
		compileMojo.webappDirectory = webappDir;
		File workDir = new File("/tmp/alcina/TestCompileMojo/gwt/work");
		compileMojo.workDir = workDir;
		MavenProject project = new MavenProject();
		Build build = new Build();
		File projectWorkDir = new File("/tmp/alcina/TestCompileMojo/work");
		projectWorkDir.mkdirs();
		workDir.mkdirs();
		build.setDirectory(workDir.getPath());
		project.setBuild(build);
		compileMojo.project = project;
		compileMojo.jvm = "/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home/bin/java";
		compileMojo.execute();
	}
}
