package sammich.auth;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import sammich.common.ApiException;
import sammich.common.ErrorCode;
import sammich.common.InvalidField;
import sammich.common.ValidationException;

/**
 * Limits the size of request bodies. Reads the whole body first, because a body without
 * Content-Length shows its size only at the end. So the answer is the same for every path, whoever
 * reads the body later. Not a bean, like {@link CredentialFilter}.
 */
class BodySizeFilter extends OncePerRequestFilter {

	static final int MAX_BYTES = 65_536;

	private final SecurityErrors errors;

	BodySizeFilter(SecurityErrors errors) {
		this.errors = errors;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		byte[] body = null;
		if (request.getContentLengthLong() <= MAX_BYTES) {
			try {
				body = request.getInputStream().readNBytes(MAX_BYTES + 1);
			}
			catch (IOException ex) {
				// The connection broke, or the body is not valid HTTP.
				this.errors.send(request, response, new ValidationException(
						List.of(new InvalidField(null, "The request body could not be read."))));
				return;
			}
		}
		if (body == null || body.length > MAX_BYTES) {
			this.errors.send(request, response, new ApiException(ErrorCode.REQUEST_TOO_LARGE,
					"The request body has more than " + MAX_BYTES + " bytes.", Map.of()));
			return;
		}
		chain.doFilter(new BufferedRequest(request, body), response);
	}

	private static class BufferedRequest extends HttpServletRequestWrapper {

		private final ServletInputStream body;

		BufferedRequest(HttpServletRequest request, byte[] body) {
			super(request);
			this.body = new BufferedBody(body);
		}

		@Override
		public ServletInputStream getInputStream() {
			return this.body;
		}

		@Override
		public BufferedReader getReader() {
			String encoding = getCharacterEncoding();
			return new BufferedReader(new InputStreamReader(this.body,
					(encoding != null) ? Charset.forName(encoding) : StandardCharsets.UTF_8));
		}

	}

	private static class BufferedBody extends ServletInputStream {

		private final ByteArrayInputStream body;

		BufferedBody(byte[] body) {
			this.body = new ByteArrayInputStream(body);
		}

		@Override
		public int read() {
			return this.body.read();
		}

		@Override
		public int read(byte[] target, int offset, int length) {
			return this.body.read(target, offset, length);
		}

		@Override
		public boolean isFinished() {
			return this.body.available() == 0;
		}

		@Override
		public boolean isReady() {
			return true;
		}

		@Override
		public void setReadListener(ReadListener listener) {
			throw new UnsupportedOperationException("The body is already complete");
		}

	}

}
