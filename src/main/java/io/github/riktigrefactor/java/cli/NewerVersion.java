package io.github.riktigrefactor.java.cli;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Whether npm has a newer version of the tool, by asking the registry for the package's dist-tags. */
final class NewerVersion {
    /** Asks a registry for a package's dist-tags, such as {@code latest}. */
    interface Registry {
        Map<String, String> distTags(String registryUrl, String packageName) throws IOException, InterruptedException;
    }

    /** The answer: {@code status} is skipped, up-to-date, newer-available or error. */
    record Result(String status, String message, String newerVersion) {}

    static final String PACKAGE_NAME = "riktig-java";
    private static final String DEFAULT_REGISTRY = "https://registry.npmjs.org/";
    private static final Pattern STRING_PAIR = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\"([^\"]*)\"");
    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)(?:-(.+))?");

    private NewerVersion() {}

    static Registry npmRegistry() {
        return (registryUrl, packageName) -> {
            String base = registryUrl.endsWith("/") ? registryUrl : registryUrl + "/";
            HttpRequest request = HttpRequest.newBuilder(URI.create(base + "-/package/" + packageName + "/dist-tags"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/json")
                    .build();
            HttpResponse<String> response = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build()
                    .send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("the registry answered HTTP " + response.statusCode());
            }
            Map<String, String> tags = new LinkedHashMap<>();
            Matcher pair = STRING_PAIR.matcher(response.body());
            while (pair.find()) {
                tags.put(pair.group(1), pair.group(2));
            }
            return tags;
        };
    }

    static Result check(String installedVersion, Map<String, String> environment, Registry registry) {
        for (String variable : new String[] {"CI", "NO_UPDATE_NOTIFIER", "RIKTIG_NO_UPDATE_CHECK"}) {
            if (environment.containsKey(variable)) {
                return new Result("skipped", "not checked, because " + variable + " is set", null);
            }
        }
        if (!VERSION.matcher(installedVersion).matches()
                || "0.0.0".equals(installedVersion)
                || installedVersion.endsWith("-SNAPSHOT")) {
            return new Result("skipped", "not checked, because this is a build from source", null);
        }
        String registryUrl = environment.getOrDefault("npm_config_registry", DEFAULT_REGISTRY);
        Map<String, String> tags;
        try {
            tags = registry.distTags(registryUrl, PACKAGE_NAME);
        } catch (IOException | RuntimeException e) {
            return new Result("error", "could not ask " + registryUrl + ": " + e.getMessage(), null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result("error", "interrupted while asking " + registryUrl, null);
        }
        boolean isPrerelease = installedVersion.contains("-");
        String newest = null;
        for (String tag : isPrerelease ? new String[] {"latest", "next"} : new String[] {"latest"}) {
            String candidate = tags.get(tag);
            if (candidate != null
                    && isNewer(candidate, installedVersion)
                    && (newest == null || isNewer(candidate, newest))) {
                newest = candidate;
            }
        }
        if (newest == null) {
            return new Result("up-to-date", "this is the newest version", null);
        }
        return new Result(
                "newer-available",
                newest + " is available; this is " + installedVersion + ". Update with: npm install --global "
                        + PACKAGE_NAME + "@latest",
                newest);
    }

    static boolean isNewer(String candidate, String installed) {
        Matcher a = VERSION.matcher(candidate);
        Matcher b = VERSION.matcher(installed);
        if (!a.matches() || !b.matches()) {
            return false;
        }
        for (int i = 1; i <= 3; i++) {
            int difference = Integer.compare(Integer.parseInt(a.group(i)), Integer.parseInt(b.group(i)));
            if (difference != 0) {
                return difference > 0;
            }
        }
        String candidatePrerelease = a.group(4);
        String installedPrerelease = b.group(4);
        if (candidatePrerelease == null || installedPrerelease == null) {
            return candidatePrerelease == null && installedPrerelease != null;
        }
        return trailingNumber(candidatePrerelease) > trailingNumber(installedPrerelease);
    }

    private static int trailingNumber(String prerelease) {
        Matcher digits = Pattern.compile("(\\d+)$").matcher(prerelease);
        return digits.find() ? Integer.parseInt(digits.group(1)) : 0;
    }
}
