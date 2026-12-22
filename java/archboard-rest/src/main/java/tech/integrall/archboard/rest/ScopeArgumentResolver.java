package tech.integrall.archboard.rest;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import tech.integrall.archboard.core.escopo.RequestContext;
import tech.integrall.archboard.core.escopo.Scope;
import tech.integrall.archboard.core.escopo.ScopeResolver;

/**
 * Entrega o {@link Scope} aos controladores, resolvido no servidor pelo {@link ScopeResolver} do
 * hospedeiro. Nenhum dado de escopo vem do corpo ou da URL (constituição, invariante de segurança 2).
 */
public final class ScopeArgumentResolver implements HandlerMethodArgumentResolver {

    private final ScopeResolver resolver;

    public ScopeArgumentResolver(ScopeResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType().equals(Scope.class);
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, ModelAndViewContainer mav, NativeWebRequest web,
                                  WebDataBinderFactory binderFactory) {
        HttpServletRequest request = web.getNativeRequest(HttpServletRequest.class);
        // O tíquete de desenho (ADR-031, item 6) só vale nas rotas de exibição, que não recebem Scope.
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.regionMatches(true, 0, DisplayController.RENDER_SCHEME, 0,
                DisplayController.RENDER_SCHEME.length())) {
            throw new tech.integrall.archboard.core.erro.UnauthenticatedException();
        }
        return resolver.resolve(context(request));
    }

    static RequestContext context(HttpServletRequest request) {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        for (String name : Collections.list(request.getHeaderNames())) {
            headers.put(name.toLowerCase(Locale.ROOT), Collections.list(request.getHeaders(name)));
        }
        return new RequestContext(request.getMethod(), request.getRequestURI(), headers, request);
    }
}
