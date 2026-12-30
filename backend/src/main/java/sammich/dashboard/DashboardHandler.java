package sammich.dashboard;

import java.io.IOException;
import java.io.InputStream;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.HttpRequestHandler;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.servlet.support.WebContentGenerator;

import sammich.dashboard.DashboardFiles.StaticFile;

/** Answers with a file of the dashboard or its 404 page. Below /api/ and /mcp nothing changes. */
class DashboardHandler extends WebContentGenerator implements HttpRequestHandler {

	private final DashboardFiles dashboard;

	DashboardHandler(DashboardFiles dashboard) {
		super(METHOD_GET, METHOD_HEAD);
		this.dashboard = dashboard;
	}

	@Override
	public void handleRequest(HttpServletRequest request, HttpServletResponse response)
			throws ServletException, IOException {
		// Decoded by Tomcat, so an encoded path cannot slip through.
		String path = request.getServletPath();
		if (isBelow(path, "/api") || isBelow(path, "/mcp")) {
			throw new NoResourceFoundException(HttpMethod.valueOf(request.getMethod()), request.getRequestURI(), path);
		}
		checkRequest(request);
		StaticFile file = this.dashboard.files().get(path);
		boolean exists = file != null;
		if (!exists) {
			file = this.dashboard.notFound();
			response.setStatus(HttpStatus.NOT_FOUND.value());
		}
		response.setHeader("Content-Security-Policy", file.contentSecurityPolicy());
		response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
		response.setHeader("Referrer-Policy", "no-referrer");
		response.setHeader("X-Content-Type-Options", "nosniff");
		// "no-cache" allows storing a file, but the browser asks before it uses it.
		response.setHeader(HttpHeaders.CACHE_CONTROL,
				(file.etag() == null) ? "public, max-age=31536000, immutable" : "no-cache");
		if (exists && file.etag() != null && new ServletWebRequest(request, response).checkNotModified(file.etag())) {
			return;
		}
		response.setContentType(file.contentType());
		response.setContentLengthLong(file.content().contentLength());
		try (InputStream content = file.content().getInputStream()) {
			content.transferTo(response.getOutputStream());
		}
	}

	private static boolean isBelow(String path, String parent) {
		return path.equals(parent) || path.startsWith(parent + "/");
	}

}
