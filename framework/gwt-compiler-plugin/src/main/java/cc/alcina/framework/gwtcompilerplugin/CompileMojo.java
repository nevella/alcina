package cc.alcina.framework.gwtcompilerplugin;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.artifact.DependencyResolutionRequiredException;
import org.apache.maven.artifact.resolver.filter.ScopeArtifactFilter;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;
import org.apache.maven.toolchain.ToolchainManager;
import org.codehaus.plexus.compiler.util.scan.InclusionScanException;
import org.codehaus.plexus.compiler.util.scan.StaleSourceScanner;
import org.codehaus.plexus.compiler.util.scan.mapping.SourceMapping;

@Mojo(name = "compile", defaultPhase = LifecyclePhase.COMPILE)
public class CompileMojo extends AbstractMojo implements GwtOptions {
	@Parameter(defaultValue = "${project}", required = true, readonly = true)
	MavenProject project;

	@Parameter(defaultValue = "${session}", readonly = true, required = true)
	protected MavenSession session;

	@Inject
	protected ToolchainManager toolchainManager;

	/**
	 * Name of the module to compile.
	 */
	@Parameter(required = true)
	private String moduleName;

	@Parameter
	private String moduleShortName;

	@Parameter(
		defaultValue = "${project.build.directory}/${project.build.finalName}",
		required = true)
	private File webappDirectory;

	@Override
	public void execute() throws MojoExecutionException, MojoFailureException {
		List<String> sourceRoots = SourcesAsResourcesHelper.filterSourceRoots(
				getLog(), project.getResources(),
				project.getCompileSourceRoots());
		if (!isStale(sourceRoots)) {
			getLog().info(
					"Compilation output seems uptodate. GWT compilation skipped.");
			return;
		}
		List<String> args = new ArrayList<>();
		args.add("com.google.gwt.dev.Compiler");
		args.addAll(CommandlineBuilder.buildArgs(getLog(), this));
		// args.addAll(compilerArgs);
		args.add(moduleName);
		Set<String> cp = new LinkedHashSet<>();
		cp.addAll(sourceRoots);
		try {
			cp.addAll(project.getCompileClasspathElements());
		} catch (DependencyResolutionRequiredException e) {
			throw new MojoExecutionException(e.getMessage(), e);
		}
		CommandLine commandLine = new CommandLine(getLog(), project, session,
				toolchainManager, Map.of(), null);
		commandLine.execute(cp, args);
		// XXX: workaround for GWT 2.7.0 not setting nocache.js lastModified
		// correctly.
		if (isStale(sourceRoots)) {
			final String shortName = getModuleShortName();
			final File nocacheJs = new File(webappDirectory,
					shortName + File.separator + shortName + ".nocache.js");
			nocacheJs.setLastModified(System.currentTimeMillis());
		}
	}

	String getModuleShortName() {
		if (Utils.isBlank(moduleShortName)) {
			// TODO: load ModuleDef to get target name
			return moduleName;
		}
		return moduleShortName;
	}

	/**
	 * Sets the granularity in milliseconds of the last modification date for
	 * testing whether the module needs recompilation.
	 */
	@Parameter(property = "lastModGranularityMs", defaultValue = "0")
	private int staleMillis;

	boolean isStale(List<String> sourceRoots) throws MojoExecutionException {
		if (!webappDirectory.exists()) {
			return true;
		}
		// TODO: take various flags into account
		final String shortName = getModuleShortName();
		final File nocacheJs = new File(webappDirectory,
				shortName + File.separator + shortName + ".nocache.js");
		if (!nocacheJs.isFile()) {
			getLog().debug(nocacheJs.getPath()
					+ " file found or is not a file: recompiling");
			return true;
		}
		if (getLog().isDebugEnabled()) {
			getLog().debug(
					"Found *.nocache.js at " + nocacheJs.getAbsolutePath());
		}
		StaleSourceScanner scanner = new StaleSourceScanner(staleMillis);
		scanner.addSourceMapping(new SourceMapping() {
			final Set<File> targetFiles = Collections.singleton(nocacheJs);

			@Override
			public Set<File> getTargetFiles(File targetDir, String source)
					throws InclusionScanException {
				return targetFiles;
			}
		});
		// sources (incl. generated ones)
		for (String sourceRoot : sourceRoots) {
			if (isStale(scanner, new File(sourceRoot), nocacheJs)) {
				return true;
			}
		}
		// compiled (processed) classes and resources (incl. processed and
		// generated ones)
		if (isStale(scanner, new File(project.getBuild().getOutputDirectory()),
				nocacheJs)) {
			return true;
		}
		// POM
		if (isStale(scanner, project.getFile(), nocacheJs)) {
			return true;
		}
		// dependencies
		ScopeArtifactFilter artifactFilter = new ScopeArtifactFilter(
				Artifact.SCOPE_COMPILE);
		for (Artifact artifact : project.getArtifacts()) {
			if (!artifactFilter.include(artifact)) {
				continue;
			}
			if (isStale(scanner, artifact.getFile(), nocacheJs)) {
				return true;
			}
		}
		return false;
	}

	boolean isStale(StaleSourceScanner scanner, File sourceFile,
			File targetFile) throws MojoExecutionException {
		if (!sourceFile.isDirectory()) {
			boolean stale = (targetFile.lastModified()
					+ staleMillis < sourceFile.lastModified());
			if (stale && getLog().isDebugEnabled()) {
				getLog().debug(
						"Source file is newer than nocache.js, recompiling: "
								+ sourceFile.getAbsolutePath());
			}
			return stale;
		}
		try {
			Set<File> sourceFiles = scanner.getIncludedSources(sourceFile,
					webappDirectory);
			boolean stale = !sourceFiles.isEmpty();
			if (stale && getLog().isDebugEnabled()) {
				StringBuilder sb = new StringBuilder();
				for (File source : sourceFiles) {
					sb.append("\n - ").append(source.getAbsolutePath());
				}
				getLog().debug(
						"Source files are newer than nocache.js, recompiling: "
								+ sb);
			}
			return stale;
		} catch (InclusionScanException e) {
			throw new MojoExecutionException("Error scanning source root: '"
					+ sourceFile.getPath() + "' for stale files to recompile.",
					e);
		}
	}

	@Override
	public String getLogLevel() {
		return "INFO";
	}

	@Override
	public String getStyle() {
		return "PRETTY";
	}

	@Override
	public Integer getOptimize() {
		return 1;
	}

	@Override
	public File getWarDir() {
		return webappDirectory;
	}

	@Override
	public File getWorkDir() {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException(
				"Unimplemented method 'getWorkDir'");
	}

	@Override
	public File getDeployDir() {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException(
				"Unimplemented method 'getDeployDir'");
	}

	@Override
	public File getExtraDir() {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException(
				"Unimplemented method 'getExtraDir'");
	}

	@Override
	public boolean isDraftCompile() {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException(
				"Unimplemented method 'isDraftCompile'");
	}

	@Override
	public String getLocalWorkers() {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException(
				"Unimplemented method 'getLocalWorkers'");
	}

	@Override
	public String getSourceLevel() {
		// TODO Auto-generated method stub
		throw new UnsupportedOperationException(
				"Unimplemented method 'getSourceLevel'");
	}
}
