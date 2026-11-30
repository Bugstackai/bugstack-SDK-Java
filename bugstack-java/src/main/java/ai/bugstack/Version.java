// SPDX-License-Identifier: Apache-2.0
package ai.bugstack;

import java.io.InputStream;
import java.util.Properties;

/** The SDK's own version, from the build. */
final class Version {
    static final String VALUE = read();

    private Version() {}

    private static String read() {
        try (InputStream in = Version.class.getResourceAsStream("bugstack.properties")) {
            if (in != null) {
                Properties p = new Properties();
                p.load(in);
                String v = p.getProperty("version");
                if (v != null && !v.isEmpty() && !v.startsWith("${")) return v;
            }
        } catch (Exception ignored) {
            // fall through
        }
        return "0.0.0-dev";
    }
}
