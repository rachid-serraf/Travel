package com.travel.auth.exception

import com.travel.auth.controller.AuthController
import com.travel.auth.dto.LoginRequest
import org.springframework.core.MethodParameter
import org.springframework.http.HttpStatus
import org.springframework.validation.BeanPropertyBindingResult
import org.springframework.validation.FieldError
import org.springframework.web.bind.MethodArgumentNotValidException
import spock.lang.Specification

import java.lang.reflect.Method
import java.util.UUID

class ApiExceptionHandlerSpec extends Specification {

    ApiExceptionHandler handler = new ApiExceptionHandler()

    def 'maps validation errors into a field map'() {
        given:
        def bindingResult = new BeanPropertyBindingResult(new Object(), 'loginRequest')
        bindingResult.addError(new FieldError('loginRequest', 'username', 'must not be blank'))
        bindingResult.addError(new FieldError('loginRequest', 'username', 'duplicate message'))
        bindingResult.addError(new FieldError('loginRequest', 'password', 'must not be blank'))
        Method method = AuthController.class.getDeclaredMethod('login', LoginRequest.class)
        def ex = new MethodArgumentNotValidException(new MethodParameter(method, 0), bindingResult)

        when:
        def response = handler.handleValidation(ex)

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        response.body == [
                status: 400,
                error: 'validation_failed',
                message: 'Request validation failed',
                fields: [
                        username: 'must not be blank',
                        password: 'must not be blank'
                ]
        ]
    }

    def 'maps business exceptions to auth error responses'() {
        given:
        def missingId = UUID.randomUUID()

        when:
        def badCredentials = handler.handleBadCredentials(new BadCredentialsException())
        def invalidRefresh = handler.handleInvalidRefresh(new InvalidRefreshTokenException())
        def disabled = handler.handleDisabled(new AccountDisabledException())
        def duplicate = handler.handleDuplicate(new DuplicateUsernameException('alice'))
        def notFound = handler.handleNotFound(new AuthUserNotFoundException(missingId))

        then:
        badCredentials.statusCode == HttpStatus.UNAUTHORIZED
        badCredentials.body == [
                status: 401,
                error: 'invalid_credentials',
                message: 'Invalid username or password'
        ]

        and:
        invalidRefresh.statusCode == HttpStatus.UNAUTHORIZED
        invalidRefresh.body.error == 'invalid_refresh_token'
        invalidRefresh.body.message == 'Refresh token is invalid or expired'

        and:
        disabled.statusCode == HttpStatus.FORBIDDEN
        disabled.body == [
                status: 403,
                error: 'account_disabled',
                message: 'Account is disabled'
        ]

        and:
        duplicate.statusCode == HttpStatus.CONFLICT
        duplicate.body == [
                status: 409,
                error: 'username_exists',
                message: 'Username already exists: alice'
        ]

        and:
        notFound.statusCode == HttpStatus.NOT_FOUND
        notFound.body == [
                status: 404,
                error: 'not_found',
                message: 'Credentials not found: ' + missingId
        ]
    }
}
