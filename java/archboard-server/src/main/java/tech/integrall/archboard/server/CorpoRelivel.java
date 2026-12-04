package tech.integrall.archboard.server;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Lê o corpo de {@code POST <api>/data} uma vez e o entrega de novo ao controlador, para a conferência do alvo da
 * incorporação ({@link AcessoDeIncorporacao}). O pedido de dados é pequeno; acima de 1 MB, o corpo não é guardado e a
 * conferência recusa.
 */
public final class CorpoRelivel extends OncePerRequestFilter {

    static final int LIMITE = 1024 * 1024;
    private final String dataPath;

    public CorpoRelivel(String apiPath) {
        this.dataPath = apiPath + "/data";
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && dataPath.equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        byte[] corpo = request.getInputStream().readNBytes(LIMITE + 1);
        chain.doFilter(corpo.length > LIMITE ? request : new Requisicao(request, corpo), response);
    }

    /** Requisição com o corpo já lido. */
    public static final class Requisicao extends HttpServletRequestWrapper {

        private final byte[] corpo;

        Requisicao(HttpServletRequest request, byte[] corpo) {
            super(request);
            this.corpo = corpo;
        }

        public byte[] corpo() {
            return corpo.clone();
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream in = new ByteArrayInputStream(corpo);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return in.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }

                @Override
                public int read() {
                    return in.read();
                }

                @Override
                public int read(byte[] b, int off, int len) {
                    return in.read(b, off, len);
                }
            };
        }

        @Override
        public java.io.BufferedReader getReader() {
            return new java.io.BufferedReader(new java.io.InputStreamReader(getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
