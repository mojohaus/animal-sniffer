package org.codehaus.mojo.animal_sniffer.maven;

/*
 * The MIT License
 *
 * Copyright (c) 2026 MojoHaus and Contributors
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

import org.codehaus.plexus.DefaultContainerConfiguration;
import org.codehaus.plexus.DefaultPlexusContainer;
import org.codehaus.plexus.PlexusConstants;
import org.codehaus.plexus.PlexusContainer;
import org.codehaus.plexus.classworlds.ClassWorld;
import org.codehaus.plexus.component.configurator.ComponentConfigurator;
import org.codehaus.plexus.component.configurator.converters.ConfigurationConverter;
import org.codehaus.plexus.component.configurator.converters.lookup.ConverterLookup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * Looks the components up by role and hint, the way the Sisu container of a Maven run does.
 */
class OverrideConfiguratorComponentTest {

    private PlexusContainer container;

    @BeforeEach
    void setUp() throws Exception {
        DefaultContainerConfiguration config = new DefaultContainerConfiguration();
        config.setClassWorld(new ClassWorld("test", getClass().getClassLoader()));
        config.setClassPathScanning(PlexusConstants.SCANNING_INDEX);
        container = new DefaultPlexusContainer(config);
    }

    @AfterEach
    void tearDown() {
        container.dispose();
    }

    @Test
    void configuratorIsFoundByRoleAndHint() throws Exception {
        assertInstanceOf(
                OverrideComponentConfigurator.class, container.lookup(ComponentConfigurator.class, "override"));
    }

    @Test
    void converterLookupIsFoundByRoleAndHintAndConvertsJdkToolchain() throws Exception {
        ConverterLookup lookup = container.lookup(ConverterLookup.class, "override");

        assertInstanceOf(JdkToolchainConverter.class, lookup.lookupConverterForType(JdkToolchain.class));
    }

    @Test
    void converterIsFoundByRoleAndHint() throws Exception {
        assertInstanceOf(JdkToolchainConverter.class, container.lookup(ConfigurationConverter.class, "JdkToolchain"));
    }
}
