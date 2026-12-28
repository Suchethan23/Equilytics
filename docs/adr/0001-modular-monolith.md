# ADR 0001 — Modular monolith
Status: accepted direction from project discussion; recorded retrospectively.

Keep existing Spring Boot package/module boundaries and single backend deployment. React separate build in same repository. Extend through service/repository/provider contracts. Avoid microservices until measured scaling or ownership needs justify them. Consequence: enforce boundaries and shared data consistency; use durable jobs for slow external work. Any architectural departure requires owner approval.
