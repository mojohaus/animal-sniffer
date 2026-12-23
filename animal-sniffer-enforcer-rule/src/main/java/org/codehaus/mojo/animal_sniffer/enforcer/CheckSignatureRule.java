package org.codehaus.mojo.animal_sniffer.enforcer;

/*
 * The MIT License
 *
 * Copyright (c) 2008 Kohsuke Kawaguchi and codehaus.org.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 *
 */

import javax.inject.Inject;
import javax.inject.Named;

import java.io.File;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.maven.artifact.Artifact;
import org.apache.maven.enforcer.rule.api.AbstractEnforcerRule;
import org.apache.maven.enforcer.rule.api.EnforcerRuleException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Dependency;
import org.apache.maven.project.MavenProject;
import org.apache.maven.shared.artifact.filter.PatternExcludesArtifactFilter;
import org.apache.maven.shared.artifact.filter.PatternIncludesArtifactFilter;
import org.codehaus.mojo.animal_sniffer.ClassFileVisitor;
import org.codehaus.mojo.animal_sniffer.ClassListBuilder;
import org.codehaus.mojo.animal_sniffer.Clazz;
import org.codehaus.mojo.animal_sniffer.SignatureChecker;
import org.codehaus.mojo.animal_sniffer.logging.Logger;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.SessionData;
import org.eclipse.aether.resolution.ArtifactRequest;
import org.eclipse.aether.resolution.ArtifactResolutionException;

/**
 * Created by IntelliJ IDEA.
 *
 * @author connollys
 * @since Sep 4, 2009 2:44:29 PM
 */
@Named("checkSignatureRule")
public class CheckSignatureRule extends AbstractEnforcerRule {
    private static final Object SIGNATURES_KEY = new Object();

    /**
     * Signature module to use.
     *
     * //required
     * //parameter
     */
    protected Signature signature;

    /**
     * Class names to ignore signatures for (wildcards accepted).
     *
     * //parameter
     */
    protected String[] ignores;

    /**
     * Annotation names to consider to ignore annotated methods, classes or fields.
     * <p>
     * By default {@value SignatureChecker#ANNOTATION_FQN} and
     * {@value SignatureChecker#PREVIOUS_ANNOTATION_FQN} are used.
     *
     * //parameter
     * @see SignatureChecker#ANNOTATION_FQN
     * @see SignatureChecker#PREVIOUS_ANNOTATION_FQN
     */
    protected String[] annotations;

    /**
     * Should dependencies be ignored.
     *
     * //parameter default-value="true"
     */
    protected boolean ignoreDependencies = true;

    /**
     * A list of artifact patterns to include. Patterns can include <code>*</code> as a wildcard match for any
     * <b>whole</b> segment, valid patterns are:
     * <ul>
     * <li><code>groupId:artifactId</code></li>
     * <li><code>groupId:artifactId:type</code></li>
     * <li><code>groupId:artifactId:type:version</code></li>
     * <li><code>groupId:artifactId:type:classifier</code></li>
     * <li><code>groupId:artifactId:type:classifier:version</code></li>
     * </ul>
     *
     * //parameter
     * @since 1.12
     */
    private String[] includeDependencies;

    /**
     * A list of artifact patterns to exclude. Patterns can include <code>*</code> as a wildcard match for any
     * <b>whole</b> segment, valid patterns are:
     * <ul>
     * <li><code>groupId:artifactId</code></li>
     * <li><code>groupId:artifactId:type</code></li>
     * <li><code>groupId:artifactId:type:version</code></li>
     * <li><code>groupId:artifactId:type:classifier</code></li>
     * <li><code>groupId:artifactId:type:classifier:version</code></li>
     * </ul>
     *
     * //parameter
     * @since 1.12
     */
    private String[] excludeDependencies;

    /**
     * Should test classes be checked.
     *
     * //parameter default-value="false"
     * @since 1.19
     */
    private boolean checkTestClasses;

    private final MavenProject project;

    private final MavenSession session;

    private final RepositorySystem repositorySystem;

    @Inject
    public CheckSignatureRule(MavenProject project, MavenSession session, RepositorySystem repositorySystem) {
        this.project = project;
        this.session = session;
        this.repositorySystem = repositorySystem;
    }

    @Override
    public void execute() throws EnforcerRuleException {
        try {
            File outputDirectory = new File(project.getBuild().getOutputDirectory());

            File testOutputDirectory = new File(project.getBuild().getTestOutputDirectory());

            if (signature.getVersion() == null || signature.getVersion().isEmpty()) {
                getLog().debug("Resolving signature " + signature.getGroupId() + ":" + signature.getArtifactId()
                        + " version from dependencies");
                String source = "dependencies";
                Dependency match = findMatchingDependency(signature, project.getDependencies());
                if (match == null) {
                    getLog().debug("Resolving signature " + signature.getGroupId() + ":" + signature.getArtifactId()
                            + " version from dependencyManagement");
                    source = "dependencyManagement";
                    match = findMatchingDependency(
                            signature, project.getDependencyManagement().getDependencies());
                }
                if (match != null) {
                    getLog().info("Resolved signature " + signature.getGroupId() + ":" + signature.getArtifactId()
                            + " version as " + match.getVersion() + " from " + source);
                    signature.setVersion(match.getVersion());
                }
            }

            getLog().info("Checking unresolved references to " + signature);

            ArtifactRequest request =
                    new ArtifactRequest(signature.createArtifact(), project.getRemoteProjectRepositories(), null);
            File signatureFile = repositorySystem
                    .resolveArtifact(session.getRepositorySession(), request)
                    .getArtifact()
                    .getFile();
            // just check code from this module

            MavenLogger logger = new MavenLogger(getLog());

            final Set<String> ignoredPackages = buildPackageList(outputDirectory, testOutputDirectory, project, logger);

            if (ignores != null) {
                for (String ignore : ignores) {
                    if (ignore == null) {
                        continue;
                    }
                    ignoredPackages.add(ignore.replace('.', '/'));
                }
            }

            final SignatureChecker signatureChecker =
                    new SignatureChecker(loadClasses(signatureFile), ignoredPackages, logger);
            signatureChecker.setCheckJars(false); // don't want to descend into jar files that have been copied to
            // the output directory as resources.

            signatureChecker.setSourcePath(buildSourcePathList(project));

            if (annotations != null) {
                signatureChecker.setAnnotationTypes(Arrays.asList(annotations));
            }

            if (checkTestClasses) {
                signatureChecker.process(new File[] {outputDirectory, testOutputDirectory});
            } else {
                signatureChecker.process(outputDirectory);
            }

            if (signatureChecker.isSignatureBroken()) {
                throw new EnforcerRuleException(
                        "Signature errors found. Verify them and ignore them with the proper annotation if needed.");
            }
        } catch (IOException e) {
            throw new EnforcerRuleException("Failed to check signatures: " + describe(e), e);
        } catch (ArtifactResolutionException e) {
            throw new EnforcerRuleException("Failed to obtain signature: " + signature, e);
        }
    }

    /**
     * Loads the signature once per build. The cache lives in the session, so a Maven daemon does not keep it after
     * the build, and a signature file rewritten during the build is loaded again.
     */
    @SuppressWarnings("unchecked")
    private Map<String, Clazz> loadClasses(File signatureFile) throws IOException {
        SessionData data = session.getRepositorySession().getData();
        Map<List<Object>, Map<String, Clazz>> cache =
                (Map<List<Object>, Map<String, Clazz>>) data.computeIfAbsent(SIGNATURES_KEY, ConcurrentHashMap::new);
        List<Object> key =
                Arrays.asList(signatureFile.getAbsoluteFile(), signatureFile.lastModified(), signatureFile.length());
        Map<String, Clazz> classes = cache.get(key);
        if (classes == null) {
            getLog().debug("Loading signature " + signatureFile);
            classes = Collections.unmodifiableMap(
                    SignatureChecker.loadClasses(Files.newInputStream(signatureFile.toPath())));
            cache.put(key, classes);
        }
        return classes;
    }

    private static Dependency findMatchingDependency(Signature signature, List<Dependency> dependencies) {
        Dependency match = null;
        for (Dependency d : dependencies) {
            if (d.getVersion() == null || d.getVersion().isEmpty()) {
                continue;
            }
            if (Objects.equals(d.getGroupId(), signature.getGroupId())
                    && Objects.equals(d.getArtifactId(), signature.getArtifactId())) {
                if ("signature".equals(d.getType())) {
                    // this is a perfect match
                    match = d;
                    break;
                }
                if ("pom".equals(d.getType())) {
                    if (match == null || "jar".equals(match.getType())) {
                        match = d;
                    }
                }
                if ("jar".equals(d.getType())) {
                    if (match == null) {
                        match = d;
                    }
                }
            }
        }
        return match;
    }

    /**
     * List of packages defined in the application.
     *
     * @param outputDirectory
     * @param logger
     */
    private Set<String> buildPackageList(
            File outputDirectory, File testOutputDirectory, MavenProject project, Logger logger) throws IOException {
        ClassListBuilder plb = new ClassListBuilder(logger);
        apply(plb, outputDirectory, testOutputDirectory, project, logger);
        return plb.getPackages();
    }

    private void apply(
            ClassFileVisitor v, File outputDirectory, File testOutputDirectory, MavenProject project, Logger logger)
            throws IOException {
        v.process(outputDirectory);
        if (checkTestClasses) {
            v.process(testOutputDirectory);
        }
        if (ignoreDependencies) {
            PatternIncludesArtifactFilter includesFilter = includeDependencies == null
                    ? null
                    : new PatternIncludesArtifactFilter(Arrays.asList(includeDependencies));
            PatternExcludesArtifactFilter excludesFilter = excludeDependencies == null
                    ? null
                    : new PatternExcludesArtifactFilter(Arrays.asList(excludeDependencies));

            Set<String> classpathScopes = new HashSet<>(
                    Arrays.asList(Artifact.SCOPE_COMPILE, Artifact.SCOPE_PROVIDED, Artifact.SCOPE_SYSTEM));
            if (checkTestClasses) {
                classpathScopes.addAll(Arrays.asList(Artifact.SCOPE_TEST, Artifact.SCOPE_RUNTIME));
            }

            logger.debug("Building list of classes from dependencies");
            for (Object o : project.getArtifacts()) {

                Artifact artifact = (Artifact) o;

                if (!artifact.getArtifactHandler().isAddedToClasspath()) {
                    logger.debug("Skipping artifact " + artifactId(artifact) + " as it is not added to the classpath.");
                    continue;
                }

                if (!classpathScopes.contains(artifact.getScope())) {
                    logger.debug("Skipping artifact " + artifactId(artifact) + " as it is not on the "
                            + (checkTestClasses ? "test" : "compile") + " classpath.");
                    continue;
                }

                if (includesFilter != null && !includesFilter.include(artifact)) {
                    logger.debug("Skipping classes in artifact " + artifactId(artifact)
                            + " as it does not match include rules.");
                    continue;
                }

                if (excludesFilter != null && !excludesFilter.include(artifact)) {
                    logger.debug("Skipping classes in artifact " + artifactId(artifact)
                            + " as it does matches exclude rules.");
                    continue;
                }

                if (artifact.getFile() == null) {
                    logger.warn("Skipping classes in artifact " + artifactId(artifact)
                            + " as there are unresolved dependencies.");
                    continue;
                }

                logger.debug("Adding classes in artifact " + artifactId(artifact) + " to the ignores");
                v.process(artifact.getFile());
            }
        }
    }

    private static String artifactId(Artifact artifact) {
        return artifact.getGroupId() + ":" + artifact.getArtifactId() + ":" + artifact.getType()
                + (artifact.getClassifier() != null ? ":" + artifact.getClassifier() : "") + ":"
                + artifact.getBaseVersion();
    }

    @SuppressWarnings("unchecked")
    private List<File> buildSourcePathList(MavenProject project) {
        List<String> compileSourceRoots = new ArrayList<>(project.getCompileSourceRoots());
        if (checkTestClasses) {
            compileSourceRoots.addAll(project.getTestCompileSourceRoots());
        }
        List<File> sourcePathList = new ArrayList<>(compileSourceRoots.size());
        for (String compileSourceRoot : compileSourceRoots) {
            sourcePathList.add(new File(compileSourceRoot));
        }
        return sourcePathList;
    }

    private static String describe(IOException e) {
        if (e instanceof NoSuchFileException) {
            return "No such file: " + ((NoSuchFileException) e).getFile();
        }
        if (e instanceof AccessDeniedException) {
            return "Access denied: " + ((AccessDeniedException) e).getFile();
        }
        return e.getMessage();
    }
}
