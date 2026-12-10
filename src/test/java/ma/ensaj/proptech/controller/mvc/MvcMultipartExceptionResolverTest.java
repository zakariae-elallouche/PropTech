package ma.ensaj.proptech.controller.mvc;

import ma.ensaj.proptech.exception.MvcMultipartExceptionResolver;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import static org.junit.jupiter.api.Assertions.*;

class MvcMultipartExceptionResolverTest {
    private final MvcMultipartExceptionResolver resolver = new MvcMultipartExceptionResolver();

    @Test
    void shouldRenderHtmlForOversizeBeforeHandlerSelection() {
        var request = new MockHttpServletRequest();
        request.setServletPath("/patrimoine/biens/10/documents");
        var result = resolver.resolveException(request,new MockHttpServletResponse(),null,
            new MaxUploadSizeExceededException(10));
        assertNotNull(result);
        assertEquals("error/status",result.getViewName());
        assertEquals(413,result.getStatus().value());
    }

    @Test
    void shouldLeaveRestMultipartErrorsToExistingJsonHandler() {
        var request = new MockHttpServletRequest();
        request.setServletPath("/api/biens/10/documents");
        assertNull(resolver.resolveException(request,new MockHttpServletResponse(),null,
            new MaxUploadSizeExceededException(10)));
    }

    @Test
    void shouldNotSwallowOtherExceptions() {
        var request = new MockHttpServletRequest();
        request.setServletPath("/patrimoine/biens/10/documents");
        assertNull(resolver.resolveException(request,new MockHttpServletResponse(),null,new IllegalStateException()));
    }
}
