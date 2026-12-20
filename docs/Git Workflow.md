# Git workflow

The repository uses shared Git hooks in `.githooks/` to check branch names and commit subjects. The rules are service-agnostic, so scopes such as `travel-service` or `payment-service` work as new microservices are added.

## Enable the hooks

From the repository root, run:

```sh
git config core.hooksPath .githooks
```

The `services` Gradle build also installs this setting when Java compilation runs (`installGitHooks`). Git hook settings are local to each clone, so run the command once for every clone. Keep the hook scripts executable when committing them so Git can run them for every contributor.

## Branch names

Use `<type>/<kebab-case-description>`:

- `feature/travel-service-crud`
- `fix/payment-timeout`
- `hotfix/login-error`
- `chore/update-dependencies`
- `refactor/user-service`
- `docs/api-guidelines`
- `test/travel-validation`
- `ci/jenkins-pipeline`
- `build/gradle-upgrade`

Allowed branch types: `feature`, `fix`, `hotfix`, `chore`, `refactor`, `docs`, `test`, `ci`, and `build`. The protected/default branch names `main` and `develop` are allowed. Use lowercase letters and digits, with hyphens between words.

## Commit messages

Use Conventional Commit format: `<type>(optional-scope): <short description>`.

Examples:

- `feat(travel-service): add create endpoint`
- `fix(payment-service): handle declined payments`
- `docs: document local setup`
- `test(user-service): cover profile validation`
- `refactor(api-gateway)!: remove legacy route`

Allowed types: `feat`, `fix`, `chore`, `refactor`, `docs`, `style`, `test`, `perf`, `ci`, `build`, and `revert`. Scope is optional and should identify the affected service or area. The first line is validated; additional commit-body lines are allowed.

These local hooks prevent accidental non-conforming commits, but can be bypassed by Git options. Configure the same checks in CI or repository hosting rules if enforcement for every contributor is required.
