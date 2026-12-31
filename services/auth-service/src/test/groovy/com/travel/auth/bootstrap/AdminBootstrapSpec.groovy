package com.travel.auth.bootstrap

import com.travel.auth.model.AuthUser
import com.travel.auth.repository.AuthUserRepository
import com.travel.security.model.Role
import org.springframework.security.crypto.password.PasswordEncoder
import spock.lang.Specification
import spock.lang.Unroll

class AdminBootstrapSpec extends Specification {

    AuthUserRepository userRepository = Mock()
    PasswordEncoder passwordEncoder = Mock()

    @Unroll
    def 'does not create admin when password is missing or blank (#password)'() {
        given:
        def bootstrap = new AdminBootstrap(userRepository, passwordEncoder, 'admin', password, 'admin@example.com')
        userRepository.findByUsername('admin') >> Optional.empty()

        when:
        bootstrap.run(null)

        then:
        0 * passwordEncoder.encode(_)
        0 * userRepository.save(_)

        where:
        password << [null, '', '   ']
    }

    def 'does not create admin when password is missing and admin already exists'() {
        given:
        def bootstrap = new AdminBootstrap(userRepository, passwordEncoder, 'admin', '', '')
        userRepository.findByUsername('admin') >>
                Optional.of(new AuthUser('admin', 'hash', Role.ADMIN, true))

        when:
        bootstrap.run(null)

        then:
        0 * passwordEncoder.encode(_)
        0 * userRepository.save(_)
    }

    def 'does not create admin when username already exists'() {
        given:
        def bootstrap = new AdminBootstrap(userRepository, passwordEncoder, 'admin', 'secret', 'admin@example.com')
        userRepository.findByUsername('admin') >> Optional.empty()
        userRepository.existsByUsername('admin') >> true

        when:
        bootstrap.run(null)

        then:
        0 * passwordEncoder.encode(_)
        0 * userRepository.save(_)
    }

    def 'creates initial admin with trimmed username and encoded password'() {
        given:
        def bootstrap = new AdminBootstrap(userRepository, passwordEncoder, ' admin ', 'secret', ' admin@example.com ')
        userRepository.findByUsername('admin') >> Optional.empty()
        userRepository.existsByUsername('admin') >> false
        passwordEncoder.encode('secret') >> 'encoded'

        when:
        bootstrap.run(null)

        then:
        1 * userRepository.save({ AuthUser user ->
            user.getUsername() == 'admin' &&
                    user.getPasswordHash() == 'encoded' &&
                    user.getRole() == Role.ADMIN &&
                    user.getEmail() == 'admin@example.com' &&
                    user.isEnabled()
        })
    }
}
