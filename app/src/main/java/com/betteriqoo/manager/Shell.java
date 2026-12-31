package com.betteriqoo.manager;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Small process runner used by both the app process and the Shizuku shell service. */
public final class Shell {
    private Shell() {}

    public static final class Result {
        public final int exit;
        public final String output;

        public Result(int exit, String output) {
            this.exit = exit;
            this.output = output;
        }
    }

    public static Result exec(String command, boolean root, long timeoutSeconds) {
        String[] argv = root
                ? new String[]{"su", "-c", command}
                : new String[]{"sh", "-c", command};
        Process process = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(argv);
            pb.redirectErrorStream(true);
            process = pb.start();
            final Process p = process;
            final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            Thread reader = new Thread(() -> {
                try (InputStream in = p.getInputStream()) {
                    byte[] chunk = new byte[8192];
                    int n;
                    while ((n = in.read(chunk)) > 0) {
                        buffer.write(chunk, 0, n);
                    }
                } catch (Throwable ignored) {
                }
            }, "shell-reader");
            reader.setDaemon(true);
            reader.start();
            boolean finished = p.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                p.waitFor(2, TimeUnit.SECONDS);
            }
            reader.join(1500);
            String output = buffer.toString(StandardCharsets.UTF_8);
            if (!finished) {
                output += "\n[timeout after " + timeoutSeconds + "s]";
            }
            int exit = finished ? p.exitValue() : 124;
            return new Result(exit, output);
        } catch (Throwable t) {
            if (process != null) process.destroyForcibly();
            return new Result(127, "[" + t.getClass().getSimpleName() + "] " + t.getMessage());
        }
    }

    public static Result exec(String command, boolean root) {
        return exec(command, root, 25);
    }

    public static String run(String command, boolean root) {
        Result result = exec(command, root);
        String out = result.output == null ? "" : result.output.trim();
        if (result.exit != 0) {
            if (!out.isEmpty()) out += "\n";
            out += "[exit " + result.exit + "]";
        }
        return out;
    }

    public static boolean rootAvailable() {
        Result result = exec("id", true, 8);
        return result.exit == 0 && result.output.contains("uid=0");
    }
}
