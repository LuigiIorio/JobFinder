package io.github.luigiiorio.jobfinder;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MultipartException;

/**
 * An address or a form written wrong, like /?levels=%zz: the bots that look for holes send many. It is a wrong request, not an ERROR of
 * the site: every ERROR sends me an email, and with too many false ones I would stop reading them.
 */
@ControllerAdvice
class UnreadableRequest {

    @ExceptionHandler({InvalidParameterException.class, MultipartException.class})
    void refuse(HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_BAD_REQUEST);
    }
}
