package org.codehaus.mojo.animal_sniffer;

import java.io.IOException;
import java.io.InputStream;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectStreamClass;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * {@link ObjectInputStream} subclass which only permits loading classes which are needed
 * by signature files. All other classes are rejected for security reasons.
 */
public class SignatureObjectInputStream extends ObjectInputStream {
    /**
     * {@link Clazz} writes a {@link java.util.LinkedHashSet}. Up to 1.23 it wrote the set that the caller passed,
     * so signature files can also contain the other set types.
     */
    private static final Set<String> ALLOWED_CLASS_NAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            Clazz.class.getName(),
            String[].class.getName(),
            "java.util.HashSet",
            "java.util.LinkedHashSet",
            "java.util.Collections$EmptySet",
            "java.util.Collections$SingletonSet")));

    public SignatureObjectInputStream(InputStream in) throws IOException {
        super(in);
    }

    // Impose restrictions on allowed classes, see
    // https://wiki.sei.cmu.edu/confluence/display/java/SER12-J.+Prevent+deserialization+of+untrusted+data
    @Override
    protected Class<?> resolveClass(ObjectStreamClass desc) throws IOException, ClassNotFoundException {
        String className = desc.getName();

        if (!ALLOWED_CLASS_NAMES.contains(className)) {
            throw new InvalidClassException(className, "Disallowed class for signature data");
        }
        return super.resolveClass(desc);
    }
}
