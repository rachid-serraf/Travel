def servicesList() {
    return [
        [id: 'api-gateway',     dir: 'services/api-gateway',     type: 'gradle', sonarName: 'API Gateway'],
        [id: 'auth-service',    dir: 'services/auth-service',    type: 'gradle', sonarName: 'Auth Service'],
        [id: 'user-service',    dir: 'services/user-service',    type: 'gradle', sonarName: 'User Service'],
        [id: 'travel-service',  dir: 'services/travel-service',  type: 'gradle', sonarName: 'Travel Service'],
        [id: 'payment-service', dir: 'services/payment-service', type: 'gradle', sonarName: 'Payment Service'],
        [id: 'frontend',        dir: 'frontend',                 type: 'node',   sonarName: 'Frontend'],
    ]
}

def changedServices() {
    def ids = (env.CHANGED_SERVICES ?: '').tokenize(' ')
    return servicesList().findAll { ids.contains(it.id) }
}

def sonarScan(String dirPath, String key, String name, String extraArgs) {
    def server = (env.SONAR_SERVER ?: 'SonarQube-Server').trim()
    def debugFlag = env.SONAR_DEBUG == 'true' ? '-X' : ''
    try {
        dir(dirPath) {
            withSonarQubeEnv(server) {
                sh """set -eu
                      echo "SonarQube server: ${server}"
                      echo "Workspace: \$WORKSPACE"
                      if [ -z "\${SONAR_HOST_URL:-}" ]; then
                          echo "ERROR: SONAR_HOST_URL is empty; check SonarQube server '${server}' in Jenkins"
                          exit 1
                      fi
                      echo "SONAR_HOST_URL=\$SONAR_HOST_URL"
                      TOKEN="\${SONAR_AUTH_TOKEN:-\${SONAR_TOKEN:-}}"
                      if [ -z "\$TOKEN" ]; then
                          echo "ERROR: no SonarQube token injected; configure credentials on server '${server}' in Jenkins"
                          exit 1
                      fi
                      echo "SonarQube token injected: yes"
                      SCANNER=\$(command -v sonar-scanner || true)
                      if [ -z "\$SCANNER" ]; then
                          echo "ERROR: sonar-scanner not found in PATH"
                          exit 127
                      fi
                      echo "sonar-scanner: \$SCANNER"
                      sonar-scanner --version
                      sonar-scanner ${debugFlag} -Dsonar.host.url="\$SONAR_HOST_URL" -Dsonar.token="\$TOKEN" -Dsonar.projectKey=${key} -Dsonar.projectName="${name}" ${extraArgs}
                """
            }
        }
    } catch (err) {
        echo "SonarQube scan failed for ${key} using server '${server}': ${err.message}"
        throw err
    }
    timeout(time: 5, unit: 'MINUTES') {
        waitForQualityGate abortPipeline: true
    }
}

def sonarArgs(svc) {
    def workspace = env.WORKSPACE
    if (svc.type == 'gradle') {
        def args = '-Dsonar.sources=src/main -Dsonar.java.binaries=build/classes/java/main -Dsonar.sourceEncoding=UTF-8'
        if (fileExists("${workspace}/${svc.dir}/src/test")) {
            args += ' -Dsonar.tests=src/test'
        }
        if (fileExists("${workspace}/${svc.dir}/build/test-results/test")) {
            args += ' -Dsonar.junit.reportPaths=build/test-results/test'
        }
        if (fileExists("${workspace}/${svc.dir}/build/reports/jacoco/test/jacocoTestReport.xml")) {
            args += ' -Dsonar.coverage.jacoco.xmlReportPaths=build/reports/jacoco/test/jacocoTestReport.xml'
        }
        return args
    }

    def args = "-Dsonar.sources=src -Dsonar.tests=src -Dsonar.test.inclusions='**/*.spec.ts' " +
               "-Dsonar.exclusions='**/node_modules/**,**/dist/**,**/*.spec.ts' " +
               '-Dsonar.typescript.tsconfigPaths=tsconfig.app.json,tsconfig.spec.json -Dsonar.sourceEncoding=UTF-8'
    if (fileExists("${workspace}/${svc.dir}/coverage/frontend/lcov.info")) {
        args += ' -Dsonar.javascript.lcov.reportPaths=coverage/frontend/lcov.info'
    }
    return args
}

pipeline {
    agent any

    parameters {
        booleanParam(
            name: 'FORCE_ALL',
            defaultValue: false,
            description: 'Run unit tests, SonarQube scans, and infrastructure validation for every service and the frontend'
        )
        string(
            name: 'SONAR_SERVER',
            defaultValue: 'SonarQube-Server',
            description: 'Jenkins SonarQube server name (Manage Jenkins > System > SonarQube servers)'
        )
        booleanParam(
            name: 'SONAR_DEBUG',
            defaultValue: false,
            description: 'Run sonar-scanner with -X debug logging'
        )
    }

    environment {
        CI = 'true'
    }

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '10'))
        timeout(time: 60, unit: 'MINUTES')
    }

    stages {
        stage('Detect Changes') {
            steps {
                script {
                    sh 'git fetch --unshallow --no-tags || true'

                    def target = env.CHANGE_TARGET ?: 'main'
                    sh "git fetch --no-tags origin +refs/heads/${target}:refs/remotes/origin/${target}"
                    
                    def changedFiles = sh(
                        script: "git diff --name-only origin/${target}...HEAD",
                        returnStdout: true
                    ).trim()
                    if (env.CHANGE_TARGET) {
                        def targetRef = "refs/remotes/origin/${env.CHANGE_TARGET}"
                        sh "git fetch --no-tags origin +refs/heads/${env.CHANGE_TARGET}:${targetRef}"
                        def mergeBase = sh(
                            script: "git merge-base HEAD ${targetRef} 2>/dev/null || true",
                            returnStdout: true
                        ).trim()
                        def baseRef = mergeBase ?: targetRef
                        changedFiles = sh(
                            script: "git diff --name-only ${baseRef} HEAD",
                            returnStdout: true
                        ).trim()
                    } else {
                        def base = env.GIT_PREVIOUS_SUCCESSFUL_COMMIT ?: 'HEAD~1'
                        changedFiles = sh(
                            script: "git diff --name-only ${base} HEAD || find . -type f",
                            returnStdout: true
                        ).trim()
                    }

                    echo "Changed files:\n${changedFiles}"

                    def files = changedFiles.readLines().collect {
                        it.startsWith('./') ? it.substring(2) : it
                    }
                    def infraPaths = [
                        'docker-compose.yml',
                        'Jenkinsfile',
                        '.env',
                        'services/build.gradle',
                        'services/settings.gradle',
                        'services/dev.gradle',
                        'services/gradlew',
                        'services/gradlew.bat',
                        'services/Dockerfile',
                    ]
                    def infra = params.FORCE_ALL || files.any {
                        it in infraPaths || it.startsWith('services/gradle/') ||
                            it.startsWith('services/common-security/') || it.startsWith('infra/')
                    }

                    env.INFRASTRUCTURE_CHANGED = infra.toString()
                    env.CHANGED_SERVICES = servicesList()
                        .findAll { svc -> infra || files.any { f -> f.startsWith(svc.dir + '/') } }
                        .collect { it.id }
                        .join(' ')

                    echo "Changed services: ${env.CHANGED_SERVICES ?: 'none'}"
                    echo "Infrastructure changed: ${env.INFRASTRUCTURE_CHANGED}"
                }
            }
        }

        stage('Infrastructure Tests') {
            when { expression { env.INFRASTRUCTURE_CHANGED == 'true' } }
            steps {
                sh(label: 'Validate Kubernetes manifests', script: 'bash infra/tests/run.sh k8s')
                sh(label: 'Validate Ansible playbooks', script: 'bash infra/tests/run.sh ansible')
                sh(label: 'Validate Vault config and policies', script: 'bash infra/tests/run.sh vault')
            }
        }

        stage('Unit Tests') {
            steps {
                script {
                    for (svc in changedServices()) {
                        echo "Testing: ${svc.id}"
                        if (svc.type == 'gradle') {
                            dir('services') {
                                sh "./gradlew --no-daemon --console=plain --project-cache-dir .gradle/${svc.id} " +
                                   ":${svc.id}:clean :${svc.id}:test"
                            }
                        } else {
                            dir(svc.dir) {
                                sh 'npm ci --no-audit --no-fund'
                                sh 'npm run test:ci'
                            }
                        }
                    }
                }
            }
            post {
                always {
                    junit(
                        testResults: 'services/*/build/test-results/test/*.xml,frontend/test-results/*.xml',
                        allowEmptyResults: true
                    )
                }
            }
        }

        stage('SonarQube Analysis & Quality Gate') {
            steps {
                script {
                    for (svc in changedServices()) {
                        if (svc.type == 'gradle') {
                            def classesDir = "${env.WORKSPACE}/${svc.dir}/build/classes/java/main"
                            if (!fileExists(classesDir)) {
                                error("Missing compiled classes at ${classesDir}; run unit tests for ${svc.id} first")
                            }
                        }
                        echo "Sonar: ${svc.sonarName}"
                        sonarScan(svc.dir, svc.id, svc.sonarName, sonarArgs(svc))
                    }
                }
            }
        }

        stage('Build & Push Images') {
            when { branch 'main' }
            steps {
                script {
                    def ids = changedServices().collect { it.id }
                    env.DEPLOY_SERVICES = ids.join(' ')
                    env.IMAGE_TAG = env.GIT_COMMIT.take(8)

                    withCredentials([usernamePassword(credentialsId: 'ghcr',
                            usernameVariable: 'GHCR_USER', passwordVariable: 'GHCR_TOKEN')]) {
                        sh 'echo "$GHCR_TOKEN" | docker login ghcr.io -u "$GHCR_USER" --password-stdin'
                        sh 'docker buildx inspect travel >/dev/null 2>&1 || docker buildx create --name travel'
                        for (svc in changedServices()) {
                            def context = svc.type == 'gradle' ? 'services' : svc.dir
                            def buildArg = svc.type == 'gradle' ? "--build-arg SERVICE=${svc.id}" : ''
                            sh "docker buildx build --builder travel --platform linux/amd64,linux/arm64 ${buildArg} " +
                               "-t ghcr.io/rachid-serraf/travel-${svc.id}:${env.IMAGE_TAG} --push ${context}"
                        }
                    }
                }
            }
        }

        stage('Deploy') {
            when {
                allOf {
                    branch 'main'
                    expression { env.DEPLOY_SERVICES?.trim() }
                }
            }
            steps {
                script {
                    def extra = groovy.json.JsonOutput.toJson([target: 'localhost',
                        services: env.DEPLOY_SERVICES.tokenize(' '), image_tag: env.IMAGE_TAG])
                    withCredentials([file(credentialsId: 'travel-kubeconfig', variable: 'KUBECONFIG')]) {
                        withEnv(["EXTRA_VARS=${extra}"]) {
                            sh 'ansible-playbook -i localhost, -c local infra/ansible/deploy.yml -e "$EXTRA_VARS"'
                        }
                    }
                }
            }
        }
    }

    post {
        always {
            cleanWs()
        }
    }
}
