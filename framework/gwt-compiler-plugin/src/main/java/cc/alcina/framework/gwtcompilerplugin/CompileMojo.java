package cc.alcina.framework.gwtcompilerplugin;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
import org.apache.maven.plugins.annotations.ResolutionScope;
import org.apache.maven.project.MavenProject;
import org.apache.maven.toolchain.ToolchainManager;
import org.codehaus.plexus.compiler.util.scan.InclusionScanException;
import org.codehaus.plexus.compiler.util.scan.StaleSourceScanner;
import org.codehaus.plexus.compiler.util.scan.mapping.SourceMapping;

@Mojo(
	name = "compile",
	defaultPhase = LifecyclePhase.PREPARE_PACKAGE,
	requiresDependencyResolution = ResolutionScope.COMPILE,
	threadSafe = true)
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
	public String moduleName;

	@Parameter
	public String moduleShortName;

	@Parameter(
		defaultValue = "${project.build.directory}/${project.build.finalName}",
		required = true)
	public File webappDirectory;

	@Parameter
	public List<String> compilerArgs = List.of();

	/**
	 * Arguments to be passed to the forked JVM (e.g. {@code -Xmx})
	 */
	@Parameter
	public List<String> jvmArgs;

	/**
	 * List of system properties to pass to the GWT compiler.
	 */
	@Parameter
	public Map<String, String> systemProperties;

	@Parameter
	public String jvm;

	/**
	 * Sets the granularity in milliseconds of the last modification date for
	 * testing whether the module needs recompilation.
	 */
	@Parameter(property = "lastModGranularityMs", defaultValue = "20")
	private int staleMillis;

	@Parameter(
		defaultValue = "${project.build.directory}/gwt/work",
		required = true)
	public File workDir;

	public String style = "pretty";

	public String logLevel = "INFO";

	@Parameter(readonly = true, defaultValue = "${plugin.artifacts}")
	List<Artifact> pluginDependencies;

	@Parameter(defaultValue = "${project.build.directory}", required = true)
	String projectBuildDir;

	String sourceLevel = "11";

	@Parameter(property = "gwt.forceCompile", defaultValue = "false")
	public boolean forceCompile;

	@Override
	public void execute() throws MojoExecutionException, MojoFailureException {
		cleanGwtUnitCache();
		jarContentsCache = new JarContentsCache(projectBuildDir);
		List<String> sourceRoots = SourcesAsResourcesHelper.filterSourceRoots(
				getLog(), project.getResources(),
				project.getCompileSourceRoots());
		getLog().info("Checking source roots");
		if (!isStale(sourceRoots) && !forceCompile) {
			getLog().info(
					"Compilation output seems uptodate. GWT compilation skipped.");
			return;
		}
		jarContentsCache.persist();
		List<String> fixedAlcinaJvmArgs = List.of(
		//@formatter:off
			"--add-opens",
			"java.base/java.lang.reflect=ALL-UNNAMED",
			"--add-opens",
			"java.base/java.lang=ALL-UNNAMED",
			"-Xss2M",
			"-Xmx2G"
		//@formatter:on
		);
		List<String> fixedAlcinaGwtArgs = List.of(
		//@formatter:off
			"-compileReport"
		//@formatter:on
		);
		List<String> args = new ArrayList<>();
		if (jvmArgs != null) {
			args.addAll(jvmArgs);
		}
		args.addAll(fixedAlcinaJvmArgs);
		if (systemProperties != null) {
			for (Map.Entry<String, String> entry : systemProperties
					.entrySet()) {
				args.add("-D" + entry.getKey() + "=" + entry.getValue());
			}
		}
		args.add("com.google.gwt.dev.Compiler");
		args.addAll(CommandlineBuilder.buildArgs(getLog(), this));
		args.addAll(fixedAlcinaGwtArgs);
		args.addAll(compilerArgs);
		args.add(moduleName);
		Set<String> cp = new LinkedHashSet<>();
		cp.addAll(sourceRoots);
		try {
			cp.addAll(project.getCompileClasspathElements());
		} catch (DependencyResolutionRequiredException e) {
			throw new MojoExecutionException(e.getMessage(), e);
		}
		cp.addAll(computePath());
		CommandLine commandLine = new CommandLine(getLog(), project, session,
				toolchainManager, Map.of(), jvm);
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

	private void cleanGwtUnitCache() {
		String unitCacheFolderPath = String.format("%s/%s", projectBuildDir,
				"gwt-unitCache");
		getLog().info(String.format("Cleaning gwt unit cache - %s",
				unitCacheFolderPath));
		File unitCacheFolder = new File(unitCacheFolderPath);
		if (unitCacheFolder.exists()) {
			Stream.of(unitCacheFolder.listFiles()).filter(File::isFile)
					.forEach(File::delete);
		}
	}

	@Override
	public String getLogLevel() {
		return logLevel;
	}

	@Override
	public String getStyle() {
		return style;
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
		return workDir;
	}

	@Override
	public File getDeployDir() {
		throw new UnsupportedOperationException(
				"Unimplemented method 'getDeployDir'");
	}

	@Override
	public File getExtraDir() {
		throw new UnsupportedOperationException(
				"Unimplemented method 'getExtraDir'");
	}

	@Override
	public boolean isDraftCompile() {
		return false;
	}

	@Override
	public String getLocalWorkers() {
		return "1";
	}

	@Override
	public String getSourceLevel() {
		return sourceLevel;
	}

	protected void collectProjectArtifactsAndClasspath(List<Artifact> artifacts,
			List<Path> theClasspathFiles) {
		artifacts.addAll(filterArtifacts(Artifact.SCOPE_COMPILE,
				Artifact.SCOPE_PROVIDED, Artifact.SCOPE_SYSTEM));
	}

	String getModuleShortName() {
		if (Utils.isBlank(moduleShortName)) {
			// TODO: load ModuleDef to get target name
			return moduleName;
		}
		return moduleShortName;
	}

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

	JarContentsCache jarContentsCache;

	boolean isStale(StaleSourceScanner scanner, File sourceFile,
			File targetFile) throws MojoExecutionException {
		if (!sourceFile.isDirectory()) {
			boolean stale = (targetFile.lastModified()
					+ staleMillis < sourceFile.lastModified());
			if (sourceFile.getName().endsWith(".jar")) {
				// since a maven re-install rebuilds jars with no content change
				stale &= jarContentsCache.isStale(getLog(), sourceFile);
			}
			if (stale && getLog().isDebugEnabled()) {
				getLog().debug(
						"Source file is newer than nocache.js, recompiling: "
								+ sourceFile.getAbsolutePath());
			}
			return stale;
		}
		/*
		 * alcina compilation always sources from jars
		 */
		return false;
		// try {
		// Set<File> sourceFiles = scanner.getIncludedSources(sourceFile,
		// webappDirectory);
		// boolean stale = !sourceFiles.isEmpty();
		// if (stale && getLog().isDebugEnabled()) {
		// StringBuilder sb = new StringBuilder();
		// for (File source : sourceFiles) {
		// sb.append("\n - ").append(source.getAbsolutePath());
		// }
		// getLog().debug(
		// "Source files are newer than nocache.js, recompiling: "
		// + sb);
		// }
		// return stale;
		// } catch (InclusionScanException e) {
		// throw new MojoExecutionException("Error scanning source root: '"
		// + sourceFile.getPath() + "' for stale files to recompile.",
		// e);
		// }
	}

	List<String> computePath() throws MojoExecutionException {
		List<Artifact> artifacts = new ArrayList<>();
		List<Path> theClasspathFiles = new ArrayList<>();
		List<String> resultList = new ArrayList<>();
		collectProjectArtifactsAndClasspath(artifacts, theClasspathFiles);
		if (pluginDependencies != null) {
			artifacts.addAll(pluginDependencies);
		}
		for (Path f : theClasspathFiles) {
			resultList.add(f.toAbsolutePath().toString());
		}
		for (Artifact artifact : artifacts) {
			getLog().debug("dealing with " + artifact);
			resultList.add(artifact.getFile().getAbsolutePath());
		}
		return resultList;
	}

	private List<Artifact> filterArtifacts(String... scopes) {
		List<String> acceptedScopes = Arrays.asList(scopes);
		return project.getArtifacts().stream().filter(
				artifact -> artifact.getArtifactHandler().isAddedToClasspath())
				.filter(artifact -> acceptedScopes.isEmpty()
						|| acceptedScopes.contains(artifact.getScope()))
				.collect(Collectors.toList());
	}
}
