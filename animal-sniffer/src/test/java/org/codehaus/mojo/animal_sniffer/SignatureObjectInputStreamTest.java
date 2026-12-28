/*
 * The MIT License
 *
 * Copyright MojoHaus and Contributors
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

package org.codehaus.mojo.animal_sniffer;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SignatureObjectInputStreamTest {
    private static final Set<String> SIGNATURES = Collections.singleton("run()V");

    @Test
    void readsSetTypesOfPublishedSignatures() throws Exception {
        assertEquals(SIGNATURES, writeAndRead(new HashSet<>(SIGNATURES)));
        assertEquals(SIGNATURES, writeAndRead(new LinkedHashSet<>(SIGNATURES)));
        assertEquals(SIGNATURES, writeAndRead(SIGNATURES));
        assertEquals(Collections.emptySet(), writeAndRead(Collections.emptySet()));
    }

    @Test
    void readsClazz() throws Exception {
        Clazz clazz = new Clazz("test/Type", SIGNATURES, "java/lang/Object", new String[] {"java/lang/Runnable"});

        assertEquals(SIGNATURES, ((Clazz) writeAndRead(clazz)).getSignatures());
    }

    @Test
    void rejectsOtherSetTypes() {
        assertThrows(InvalidClassException.class, () -> writeAndRead(new TreeSet<>(SIGNATURES)));
    }

    private static Object writeAndRead(Object value) throws IOException, ClassNotFoundException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(value);
        }
        try (ObjectInputStream in = new SignatureObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return in.readObject();
        }
    }
}
