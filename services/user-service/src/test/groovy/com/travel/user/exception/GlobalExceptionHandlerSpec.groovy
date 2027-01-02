package com.travel.user.exception

import com.travel.user.dto.error.ErrorResponseDTO
import jakarta.persistence.EntityNotFoundException
import org.springframework.core.MethodParameter
import org.springframework.http.HttpStatus
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.validation.BeanPropertyBindingResult
import org.springframework.validation.FieldError
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.context.request.ServletWebRequest
import org.springframework.mock.web.MockHttpServletRequest
import spock.lang.Specification

class GlobalExceptionHandlerSpec extends Specification {

    GlobalExceptionHandler handler = new GlobalExceptionHandler()
    ServletWebRequest request = new ServletWebRequest(new MockHttpServletRequest(
            'POST', '/api/users'))

    def 'global exception preserves status and message'() {
        given:
        def exception = new GlobalException('User unavailable', HttpStatus.CONFLICT)

        when:
        def response = handler.handleGlobalException(exception, request)

        then:
        response.statusCode == HttpStatus.CONFLICT
        response.body.status == 409
        response.body.message == 'User unavailable'
        response.body.path == '/api/users'
    }

    def 'global exception exposes its status'() {
        given:
        def exception = new GlobalException('Forbidden', HttpStatus.FORBIDDEN)

        expect:
        exception.message == 'Forbidden'
        exception.status == HttpStatus.FORBIDDEN
    }

    def 'bad request handler returns 400 response'() {
        expect:
        assertResponse(handler.handleBadRequest(new IllegalArgumentException('Invalid user'), request),
                HttpStatus.BAD_REQUEST, 'Invalid user')
    }

    def 'not found handler returns 404 response'() {
        expect:
        assertResponse(handler.handleNotFound(new EntityNotFoundException('Missing'), request),
                HttpStatus.NOT_FOUND, 'Missing')
    }

    def 'conflict handler returns 409 response'() {
        expect:
        assertResponse(handler.handleConflict(new IllegalStateException('Duplicate'), request),
                HttpStatus.CONFLICT, 'Duplicate')
    }

    def 'validation handler returns field errors'() {
        given:
        def bindingResult = new BeanPropertyBindingResult(new Object(), 'request')
        bindingResult.addError(new FieldError('request', 'email', 'Invalid email'))
        def method = GlobalExceptionHandler.getDeclaredMethod(
                'handleValidationException', MethodArgumentNotValidException, org.springframework.web.context.request.WebRequest)
        def exception = new MethodArgumentNotValidException(
                new MethodParameter(method, 0), bindingResult)

        when:
        def response = handler.handleValidationException(exception, request)

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        response.body.message == 'Validation failed'
        response.body.validationErrors == [email: 'Invalid email']
    }

    def 'forbidden handler returns 403 response'() {
        expect:
        assertResponse(handler.handleForbidden(new AccessDeniedException('Denied'), request),
                HttpStatus.FORBIDDEN, 'Access Denied')
    }

    def 'unexpected exception handler returns 500 response'() {
        expect:
        assertResponse(handler.handleUnexpectedException(new RuntimeException('Failure'), request),
                HttpStatus.INTERNAL_SERVER_ERROR, 'An unexpected error occurred')
    }

    def 'unauthorized handler returns 401 response'() {
        expect:
        assertResponse(handler.handleUnauthorized(new UsernameNotFoundException('Unknown'), request),
                HttpStatus.UNAUTHORIZED, 'you are not authorized to do this')
    }

    def 'method not allowed handler returns 405 response'() {
        given:
        def exception = new HttpRequestMethodNotSupportedException('DELETE')

        expect:
        assertResponse(handler.handleMethodNotAllowed(exception, request),
                HttpStatus.METHOD_NOT_ALLOWED, 'Method not allowed')
    }

    private static void assertResponse(
            org.springframework.http.ResponseEntity<ErrorResponseDTO> response,
            HttpStatus status,
            String message) {
        assert response.statusCode == status
        assert response.body.status == status.value()
        assert response.body.message == message
        assert response.body.path == '/api/users'
    }
}
