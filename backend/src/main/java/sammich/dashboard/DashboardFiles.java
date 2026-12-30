package sammich.dashboard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.web.util.UriUtils;

/**
 * All files of the dashboard, by the path of their request. They are listed once at startup, so no other file can be
 * reached. The content stays in the jar.
 */
record DashboardFiles(Map<String, StaticFile> files, StaticFile notFound) {

	/** Next.js puts a hash into the names of all files in this folder. */
	private static final String HASHED = "/_next/static/";

	private static final Pattern SCRIPT = Pattern.compile("<script\\b([^>]*)>(.*?)</script>", Pattern.DOTALL);

	private static final Pattern SOURCE = Pattern.compile("\\ssrc=");

	/**
	 * One file.
	 * @param etag null for files with a hash in their name, which never change
	 */
	record StaticFile(Resource content, String contentType, String contentSecurityPolicy, String etag) {
	}

	/** @param location a folder with a slash at the end, for example "classpath:/dashboard/" */
	static DashboardFiles load(String location) throws IOException {
		PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
		String root = decoded(resolver.getResource(location + "index.html"));
		root = root.substring(0, root.length() - "/index.html".length());
		Map<String, StaticFile> files = new HashMap<>();
		for (Resource resource : resolver.getResources(location + "**")) {
			if (!resource.isReadable()) {
				continue;
			}
			String path = decoded(resource).substring(root.length());
			// Next.js also writes the 404 page as "/_not-found", which would be an existing page.
			if (path.endsWith("/") || path.startsWith("/_not-found")) {
				continue;
			}
			StaticFile file = read(path, resource);
			files.put(path, file);
			if (path.equals("/index.html")) {
				files.put("/", file);
			}
			else if (path.endsWith(".html")) {
				// The address of a page is the name of its file without the ending.
				files.put(path.substring(0, path.length() - ".html".length()), file);
			}
		}
		StaticFile notFound = files.get("/404.html");
		if (notFound == null) {
			throw new IllegalStateException("The dashboard has no 404.html");
		}
		return new DashboardFiles(Map.copyOf(files), notFound);
	}

	private static StaticFile read(String path, Resource resource) throws IOException {
		MediaType type = MediaTypeFactory.getMediaType(path).orElse(MediaType.APPLICATION_OCTET_STREAM);
		boolean isText = type.getType().equals("text");
		String contentType = isText ? type + ";charset=UTF-8" : type.toString();
		if (path.startsWith(HASHED)) {
			return new StaticFile(resource, contentType, policy(""), null);
		}
		byte[] content = resource.getContentAsByteArray();
		String scripts = path.endsWith(".html") ? hashesOfInlineScripts(new String(content, StandardCharsets.UTF_8)) : "";
		// Weak, because Tomcat compresses only files without a strong one.
		return new StaticFile(resource, contentType, policy(scripts), "W/\"" + sha256(content) + "\"");
	}

	/** Next.js writes the data of a page into inline scripts. Only exactly these may run. */
	private static String hashesOfInlineScripts(String html) {
		StringBuilder hashes = new StringBuilder();
		Matcher script = SCRIPT.matcher(html);
		while (script.find()) {
			if (!SOURCE.matcher(script.group(1)).find()) {
				hashes.append(" 'sha256-")
					.append(sha256(script.group(2).getBytes(StandardCharsets.UTF_8)))
					.append('\'');
			}
		}
		return hashes.toString();
	}

	private static String policy(String scriptHashes) {
		return "default-src 'self'; script-src 'self'" + scriptHashes
				+ "; object-src 'none'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'";
	}

	private static String sha256(byte[] content) {
		try {
			return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(content));
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException(ex);
		}
	}

	/** Special characters in file names are encoded in the address of a resource, but not in the path of a request. */
	private static String decoded(Resource resource) throws IOException {
		return UriUtils.decode(resource.getURL().toString(), StandardCharsets.UTF_8);
	}

}
