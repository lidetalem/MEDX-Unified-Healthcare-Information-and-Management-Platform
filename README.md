# MedNexus - Unified Healthcare Information and Management Platform

React + Spring Boot (Java 21) + PostgreSQL.

## Run on your PC without Docker

Needs Java 21 (JDK), Maven, Node.js 22.12 or newer, and a PostgreSQL database.
The easiest database is a free Neon one, so there is nothing to install for it.
Use a separate one from the online app's database.

Terminal 1, the API (Windows PowerShell):

    cd backend
    $env:DATABASE_URL="postgresql://..."   # your Neon connection string, pooling off
    mvn spring-boot:run

On macOS or Linux use `export DATABASE_URL="postgresql://..."` instead.

Terminal 2, the website:

    cd frontend
    npm install
    npm run dev

Open http://localhost:5173 and sign in as `superadmin` / `Admin@12345`.

## Run on your PC with Docker (optional)

Needs only [Docker Desktop](https://www.docker.com/products/docker-desktop/).

    git clone <repository-url>
    cd <repository-folder>
    docker compose up --build

Open http://localhost:3000 and sign in as `superadmin` / `Admin@12345` (local only).
Stop with `Ctrl+C`. `docker compose down` keeps your data, `docker compose down -v` erases it.
To change ports or passwords, copy `.env.example` to `.env`.

## Demo data (optional)

Start the backend once, then run `database/seed-demo.sql` against its database:

- Neon: open **SQL Editor**, paste the whole file and click **Run**.
- Docker (macOS, Linux, Git Bash): `docker compose exec -T database psql -U med -d med_db < database/seed-demo.sql`

It adds invented institutions, staff, patients and records. All demo accounts use `Demo@12345`
(for example `hosp.admin`, `hosp.doctor`, `patient.abebe`). Use it for demonstrations only.

### Demo accounts

These work after the demo data is loaded. Password for all of them: `Demo@12345`

| Username | Role |
|---|---|
| `hosp.admin` | Hospital admin |
| `hosp.doctor` | Doctor |
| `hosp.doctor2` | Doctor (pediatrics) |
| `hosp.nurse` | Nurse |
| `hosp.reception` | Receptionist |
| `hosp.lab` | Lab technician |
| `hosp.pharmacist` | Pharmacist |
| `hosp.cashier` | Cashier |
| `clinic.admin` | Clinic admin |
| `clinic.doctor` | Clinic doctor |
| `clinic.reception` | Clinic receptionist |
| `hc.admin` | Health center admin |
| `hc.doctor` | Health center doctor |
| `pharmacy.admin` | Pharmacy admin |
| `patient.abebe` | Patient |

The `superadmin` password is the `SUPER_ADMIN_PASSWORD` you set when deploying (`Admin@12345` on your own PC).

## Deploy: Neon (database), Render (API), Vercel (website)

1. **Neon**: create a project. Copy the connection string with **connection pooling turned off**.
2. **Render**: New > Blueprint > choose this repository. Enter:
   - `DATABASE_URL`: the Neon connection string
   - `SUPER_ADMIN_PASSWORD`: your own, at least 10 characters
   - `CORS_ALLOWED_ORIGINS`: put `http://localhost` for now
3. **Vercel**: import this repository, set **Root Directory** to `frontend`, and add the variable
   `VITE_API_BASE_URL` = `https://<your-render-service>.onrender.com/api/v1`
4. Back in **Render**, set `CORS_ALLOWED_ORIGINS` to your Vercel address (no trailing slash) and redeploy.

The free Render service sleeps when idle, so the first request afterwards is slow.
Uploaded files are stored in the database online, so they count toward Neon's storage limit.

This is a student/demo setup. Do not put real patient data in it.
