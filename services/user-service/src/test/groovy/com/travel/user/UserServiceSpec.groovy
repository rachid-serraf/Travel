package com.travel.user

import com.travel.security.model.Role
import com.travel.user.client.AuthServiceClient
import com.travel.user.dto.CreateUserRequest
import com.travel.user.dto.CredentialsResponse
import com.travel.user.dto.UpdateUserRequest
import com.travel.user.model.User
import com.travel.user.repository.UserRepository
import com.travel.user.service.UserService
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.access.AccessDeniedException
import spock.lang.Specification

class UserServiceSpec extends Specification {

    UserRepository repository = Mock()
    AuthServiceClient authClient = Mock()
    UserService service = new UserService(repository, authClient)

    def setup() {
        authClient.findAllCredentials(_) >> []
        def now = java.time.Instant.now()
        def jwt = new Jwt('token', now, now.plusSeconds(600), [alg: 'none'],
                [sub: UUID.randomUUID().toString()])
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, [], jwt.subject))
    }

    def cleanup() {
        SecurityContextHolder.clearContext()
    }

    def 'rolls back credentials when profile save fails'() {
        given:
        def id = UUID.randomUUID()
        def request = new CreateUserRequest(
                'alice', 'Password123!', 'Alice', 'alice@example.com', Role.TRAVELER)
        repository.existsByEmailIgnoreCase(request.email()) >> false
        repository.existsByNameIgnoreCase(request.name()) >> false
        authClient.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', 'Bearer token') >>
                new CredentialsResponse(id, 'alice', Role.TRAVELER)
        repository.saveAndFlush(_ as User) >> { throw new RuntimeException('db down') }

        when:
        service.create(request, 'Bearer token')

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.INTERNAL_SERVER_ERROR.value()
        1 * authClient.deleteCredentials(id, 'Bearer token')
    }

    def 'findById throws 404 when user does not exist'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.empty()

        when:
        service.findById(id)

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.NOT_FOUND.value()
        ex.reason == 'User not found'
    }

    def 'create rejects duplicate email before calling auth service'() {
        given:
        def request = new CreateUserRequest(
                'alice', 'Password123!', 'Alice', 'alice@example.com', Role.TRAVELER)
        repository.existsByEmailIgnoreCase(request.email()) >> true

        when:
        service.create(request, 'Bearer token')

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.CONFLICT.value()
        ex.reason == 'Email already exists'
        0 * authClient.createCredentials(_, _, _, _, _)
    }

    def 'create maps auth service conflict to 409'() {
        given:
        def request = new CreateUserRequest(
                'alice', 'Password123!', 'Alice', 'alice@example.com', Role.TRAVELER)
        repository.existsByEmailIgnoreCase(request.email()) >> false
        repository.existsByNameIgnoreCase(request.name()) >> false
        authClient.createCredentials(
                'alice', 'Password123!', Role.TRAVELER, 'alice@example.com', 'Bearer token') >> {
            throw new IllegalStateException('Username already exists')
        }

        when:
        service.create(request, 'Bearer token')

        then:
        def ex = thrown(ResponseStatusException)
        ex.statusCode.value() == HttpStatus.CONFLICT.value()
        ex.reason == 'Username already exists'
    }

    def 'deletes credentials before deleting profile'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.of(new User(id, 'Bob', 'bob@example.com'))

        when:
        service.delete(id, 'Bearer token')

        then:
        1 * authClient.deleteCredentials(id, 'Bearer token')

        then:
        1 * repository.deleteById(id)
    }

    def 'does not delete profile when deleting credentials fails'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.of(new User(id, 'Bob', 'bob@example.com'))
        authClient.deleteCredentials(id, 'Bearer token') >> {
            throw new IllegalStateException('auth down')
        }

        when:
        service.delete(id, 'Bearer token')

        then:
        thrown(IllegalStateException)
        0 * repository.deleteById(_)
    }

    def 'does not allow an admin to edit their own profile or role'() {
        given:
        def id = UUID.fromString('00000000-0000-0000-0000-000000000001')
        def jwt = new Jwt('token', java.time.Instant.now(), java.time.Instant.now().plusSeconds(600),
                [alg: 'none'], [sub: id.toString()])
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, [], jwt.subject))
        def request = new UpdateUserRequest(
                'Alice', 'Admin', 'Alice', 'alice@example.com', Role.MANAGER,
                com.travel.security.model.Gender.FEMALE, 'Address', 'Phone')

        when:
        service.update(id, request, 'Bearer token')

        then:
        def ex = thrown(AccessDeniedException)
        ex.message == 'You cannot edit your own account here'
        0 * repository.save(_)
        0 * authClient.updateCredentials(_, _, _, _)
    }

    def 'does not allow deleting an administrator account'() {
        given:
        def id = UUID.randomUUID()
        repository.findById(id) >> Optional.of(new User(
                id, 'Admin', 'Admin', 'admin', 'admin@example.com',
                com.travel.security.model.Gender.MALE, Role.ADMIN, 'Address', 'Phone'))

        when:
        service.delete(id, 'Bearer token')

        then:
        def ex = thrown(AccessDeniedException)
        ex.message == 'Administrator accounts cannot be deleted here'
        0 * authClient.deleteCredentials(_, _)
        0 * repository.deleteById(_)
    }
}
