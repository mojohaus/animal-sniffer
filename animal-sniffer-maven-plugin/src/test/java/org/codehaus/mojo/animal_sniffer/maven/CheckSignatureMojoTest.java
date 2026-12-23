package org.codehaus.mojo.animal_sniffer.maven;

/*
 * The MIT License
 *
 * Copyright (c) 2026 codehaus.org.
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
 */

import java.io.File;
import java.io.IOException;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import org.apache.maven.model.Dependency;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.project.MavenProject;
import org.codehaus.mojo.animal_sniffer.Clazz;
import org.eclipse.aether.DefaultRepositorySystemSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CheckSignatureMojoTest {
    @Test
    void parsesUnclassifiedCoordinates() {
        // Original short-form three-part command-line coordinates remain supported
        CheckSignatureMojo mojo = new CheckSignatureMojo(null);

        mojo.setSignature("test:api:1.0");

        assertEquals("test", mojo.signature.getGroupId());
        assertEquals("api", mojo.signature.getArtifactId());
        assertNull(mojo.signature.getClassifier());
        assertEquals("1.0", mojo.signature.getVersion());
    }

    @Test
    void parsesClassifiedCoordinates() {
        // Full coordinates select a classified signature
        CheckSignatureMojo mojo = new CheckSignatureMojo(null);

        mojo.setSignature("test:api:signature:test-classifier:2.0");

        assertEquals("test", mojo.signature.getGroupId());
        assertEquals("api", mojo.signature.getArtifactId());
        assertEquals("test-classifier", mojo.signature.getClassifier());
        assertEquals("2.0", mojo.signature.getVersion());
    }

    @Test
    void matchesClassifierForVersionInference() {
        // Version inference should not cross classified artifact variants
        Signature signature = new Signature();
        signature.setGroupId("test");
        signature.setArtifactId("api");
        signature.setClassifier("test-classifier");
        Dependency unclassified = dependency(null, "1.0");
        Dependency classified = dependency("test-classifier", "2.0");

        Dependency match =
                CheckSignatureMojo.findMatchingDependency(signature, Arrays.asList(unclassified, classified));

        assertSame(classified, match);
    }

    @Test
    void failsWhenSignatureVersionCannotBeInferred() {
        // issue-24: neither the configuration nor the project's dependencies give a version
        CheckSignatureMojo mojo = new CheckSignatureMojo(null);
        mojo.project = new MavenProject();
        mojo.signature = new Signature();
        mojo.signature.setGroupId("org.codehaus.mojo.signature");
        mojo.signature.setArtifactId("java14");

        MojoExecutionException e = assertThrows(MojoExecutionException.class, mojo::execute);

        assertEquals(
                "For artifact {org.codehaus.mojo.signature:java14:signature:}: The version cannot be empty.",
                e.getMessage());
    }

    @Test
    void loadsSignatureOncePerSession(@TempDir Path directory) throws Exception {
        File signature = writeSignature(directory, "test/First");
        DefaultRepositorySystemSession session = new DefaultRepositorySystemSession();

        Map<String, Clazz> classes = CheckSignatureMojo.loadClasses(session, signature);

        assertSame(classes, CheckSignatureMojo.loadClasses(session, signature));
        assertNotSame(classes, CheckSignatureMojo.loadClasses(new DefaultRepositorySystemSession(), signature));
    }

    @Test
    void reloadsRewrittenSignature(@TempDir Path directory) throws Exception {
        DefaultRepositorySystemSession session = new DefaultRepositorySystemSession();
        CheckSignatureMojo.loadClasses(session, writeSignature(directory, "test/First"));

        File rewritten = writeSignature(directory, "test/First", "test/Second");

        assertEquals(
                new HashSet<>(Arrays.asList("test/First", "test/Second")),
                CheckSignatureMojo.loadClasses(session, rewritten).keySet());
    }

    private static File writeSignature(Path directory, String... classNames) throws IOException {
        Path file = directory.resolve("test.signature");
        try (ObjectOutputStream out = new ObjectOutputStream(new GZIPOutputStream(Files.newOutputStream(file)))) {
            for (String className : classNames) {
                out.writeObject(new Clazz(className, new HashSet<>(), "java/lang/Object", new String[0]));
            }
            out.writeObject(null);
        }
        return file.toFile();
    }

    private static Dependency dependency(String classifier, String version) {
        Dependency dependency = new Dependency();
        dependency.setGroupId("test");
        dependency.setArtifactId("api");
        dependency.setClassifier(classifier);
        dependency.setType("signature");
        dependency.setVersion(version);
        return dependency;
    }
}
