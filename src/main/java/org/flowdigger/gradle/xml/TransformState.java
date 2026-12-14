/* (C)2026 */
package org.flowdigger.gradle.xml;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Records, per output file, the input/output size, timestamp and content hash observed right
 * after a successful transformation, together with a fingerprint of the transformation
 * definition. Size and timestamp give a fast path; the hash covers touched-but-unchanged files.
 *
 * <p>When Gradle cannot run a task incrementally (for example after a build classpath change),
 * outputs whose record still matches both input and output on disk can be reused.</p>
 */
final class TransformState {
    private static final String HEADER = "#xml-transform-state v2";
    private static final String FINGERPRINT = "fingerprint\t";

    private final File file;
    private final String fingerprint;
    private final Map<String, String> entries;

    private TransformState(File file, String fingerprint, Map<String, String> entries) {
        this.file = file;
        this.fingerprint = fingerprint;
        this.entries = new ConcurrentHashMap<>(entries);
    }

    static TransformState load(File file) {
        Map<String, String> entries = new TreeMap<>();
        String fingerprint = null;
        if (file.isFile()) {
            try (BufferedReader reader =
                    Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
                String line = reader.readLine();
                if (HEADER.equals(line)) {
                    while ((line = reader.readLine()) != null) {
                        if (line.startsWith(FINGERPRINT)) {
                            fingerprint = line.substring(FINGERPRINT.length());
                            continue;
                        }
                        int tab = line.indexOf('\t');
                        if (tab > 0) {
                            entries.put(line.substring(0, tab), line.substring(tab + 1));
                        }
                    }
                }
            } catch (IOException e) {
                entries.clear();
                fingerprint = null;
            }
        }
        return new TransformState(file, fingerprint, entries);
    }

    String fingerprint() {
        return fingerprint;
    }

    TransformState withFingerprint(String newFingerprint, boolean keepEntries) {
        return new TransformState(file, newFingerprint, keepEntries ? entries : Map.of());
    }

    boolean isCurrent(File input, File output) {
        String recorded = entries.get(key(output));
        if (recorded == null || !output.isFile()) {
            return false;
        }
        String[] parts = recorded.split("\t", -1);
        if (parts.length != 7 || !parts[0].equals(input.getAbsolutePath())) {
            return false;
        }
        return matches(input, parts[1], parts[2], parts[3])
                && matches(output, parts[4], parts[5], parts[6]);
    }

    void record(File input, File output) {
        if (output.isFile()) {
            entries.put(
                    key(output),
                    input.getAbsolutePath() + "\t" + describe(input) + "\t" + describe(output));
        } else {
            entries.remove(key(output));
        }
    }

    void forget(File output) {
        entries.remove(key(output));
    }

    java.util.List<File> outputsNotIn(java.util.Set<File> outputs) {
        java.util.Set<String> keep = new java.util.HashSet<>();
        outputs.forEach(output -> keep.add(key(output)));
        java.util.List<File> stale = new java.util.ArrayList<>();
        entries.keySet().stream()
                .filter(k -> !keep.contains(k))
                .sorted()
                .forEach(k -> stale.add(new File(k)));
        return stale;
    }

    void retainOnly(java.util.Set<File> outputs) {
        java.util.Set<String> keep = new java.util.HashSet<>();
        outputs.forEach(output -> keep.add(key(output)));
        entries.keySet().retainAll(keep);
    }

    void save() {
        try {
            File parent = file.getParentFile();
            if (parent != null) {
                Files.createDirectories(parent.toPath());
            }
            File tmp = new File(parent, file.getName() + ".tmp");
            try (BufferedWriter writer =
                    Files.newBufferedWriter(tmp.toPath(), StandardCharsets.UTF_8)) {
                writer.write(HEADER);
                writer.newLine();
                if (fingerprint != null) {
                    writer.write(FINGERPRINT + fingerprint);
                    writer.newLine();
                }
                for (Map.Entry<String, String> entry : new TreeMap<>(entries).entrySet()) {
                    writer.write(entry.getKey() + "\t" + entry.getValue());
                    writer.newLine();
                }
            }
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // State only enables reuse; losing it causes a full transform next time.
            file.delete();
        }
    }

    private static String key(File output) {
        return output.getAbsolutePath();
    }

    private static String describe(File file) {
        return file.length() + "\t" + file.lastModified() + "\t" + hash(file);
    }

    private static boolean matches(File file, String length, String modified, String hash) {
        if (!String.valueOf(file.length()).equals(length)) {
            return false;
        }
        return String.valueOf(file.lastModified()).equals(modified) || hash(file).equals(hash);
    }

    private static String hash(File file) {
        try (java.io.InputStream in = Files.newInputStream(file.toPath())) {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) >= 0) {
                digest.update(buffer, 0, read);
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (Exception e) {
            return "unreadable";
        }
    }
}
