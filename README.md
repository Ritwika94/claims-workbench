# ProtectYou Claims Workbench

A full-stack claims workbench for adjusters: manage a caseload, review claim detail, move claims through a
governed lifecycle, set reserves, attach documents, message partner repairers, and see outstanding liability.

* **Backend** – Java 21, Spring Boot 3.3, Spring Data JPA, Flyway, H2 (file mode), springdoc OpenAPI
* **Frontend** – React 18, TypeScript, Vite, TanStack Query
* **Tests** – JUnit 5 + MockMvc (backend), Vitest + Testing Library (frontend)

```
claims-workbench/
├── backend/            Spring Boot service (REST API, domain, persistence, async outbox)
├── frontend/           React SPA
├── docs/               API notes, architecture decision records (ADRs), AI Working Journal
└── README.md
```

## Run locally

Prerequisites: **JDK 21**, **Maven 3.9+**, **Node 20+**.

```bash
# 1) Backend  → http://localhost:8080   
cd backend
mvn spring-boot:run

# 2) Frontend → http://localhost:5173   
cd frontend
npm install
npm run dev
```

On first start the backend creates `backend/data/claims.mv.db` and seeds ~40 realistic claims across six
markets (SG, HK, AU, MY, TH, ID), 5 adjusters and partner repairers. Delete `backend/data/` to reset.
Pick who you are with the **"Acting as"** dropdown (top right). Priya Raman owns SG claims and has a low
approval authority – good for demonstrating the authority-limit rule.

```bash
# Tests
cd backend  && mvn test
cd frontend && npm test          # also: npm run typecheck, npm run build
```


## AI usage

AI assistance was used throughout; see [`docs/AI_WORKING_JOURNAL.md`](docs/AI_WORKING_JOURNAL.md).
