package ma.ensaj.proptech.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/** Une erreur multipart peut survenir avant la sélection d'un contrôleur MVC. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MvcMultipartExceptionResolver implements HandlerExceptionResolver {
    @Override
    public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
            Object handler, Exception exception) {
        if (request.getServletPath().startsWith("/patrimoine/")
                && exception instanceof MaxUploadSizeExceededException) {
            return new MvcExceptionHandler().volumineux();
        }
        return null; // Les API conservent leurs resolvers JSON existants.
    }
}
