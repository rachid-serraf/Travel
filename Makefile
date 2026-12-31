.PHONY: up down db-up db-down services-up services-down frontend frontend-deps test test-front test-back help

COMPOSE ?= docker compose
SERVICES_DIR := services
FRONTEND_DIR := frontend

help:
	@printf '%s\n' \
		'up              Start databases, backend services, and frontend' \
		'down            Stop backend services and databases' \
		'db-up           Start PostgreSQL and Neo4j' \
		'db-down         Stop PostgreSQL and Neo4j' \
		'services-up     Start all Spring Boot services' \
		'services-down  Stop all Spring Boot services' \
		'frontend        Run the Angular frontend' \
		'test-front      Run frontend tests once' \
		'test-back       Run backend tests' \
		'test            Run frontend and backend tests'

db-up:
	$(COMPOSE) up -d postgres neo4j

db-down:
	$(COMPOSE) down

db-down-v:
	$(COMPOSE) down -v

services-up:
	cd $(SERVICES_DIR) && ./gradlew dev up

services-down:
	cd $(SERVICES_DIR) && ./gradlew dev down

frontend/node_modules/.package-lock.json: frontend/package.json frontend/package-lock.json
	cd $(FRONTEND_DIR) && npm ci

frontend-deps: frontend/node_modules/.package-lock.json

frontend: frontend-deps
	cd $(FRONTEND_DIR) && npm start

test-front: frontend-deps
	cd $(FRONTEND_DIR) && npm run test:ci

test-back:
	cd $(SERVICES_DIR) && ./gradlew test

test: test-front test-back

up: db-up services-up frontend

down: services-down db-down
