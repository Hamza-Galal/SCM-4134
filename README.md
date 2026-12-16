# SCM-4134 — Training: Enrolment Service + Seat Capacity Service

| Item | Value |
|---|---|
| Assignment number (N) | **4134** (student ID 2124133 → last four digits 4133 + 1) |
| Project | Training: Service A = Enrolment Service, Service B = Seat Capacity Service |
| Business rules | One active enrolment per team per course; at most **5** seats per enrolment |
| Resources / initial capacities | `4134-R1` = **4154**, `4134-R2` = **4159**, `4134-R3` = **4164** |
| Kubernetes namespace | `scm-4134` |
| Images | `scm-4134-enrolment-service:<version>`, `scm-4134-seat-capacity-service:<version>` |
| Configuration record | `assignment-config.json` |

## Architecture
- **Service B** (`service-b-seat-capacity`): owns all capacity data (in memory). gRPC on 9090, HTTP health on 8081.
- **Service A** (`service-a-enrolment`): owns enrolments. REST + OpenAPI, SOAP 1.1 (+WSDL), WebSocket, JWT security.
  It reads/changes capacity only by calling Service B over gRPC. SOAP and gRPC are internal (no public exposure).
- `contracts`: `availability.proto` (gRPC), `soap/` (WSDL and executable SOAP XML requests).

## Dependency versions
Java 21 · Maven 3.9.x · Spring Boot 3.3.5 (Spring Framework 6.1.x, Spring Security 6.3.x, Spring Web Services 4.0.x)
· grpc-java 1.64.0 · protobuf 3.25.3 · springdoc-openapi 2.6.0 · JAXB runtime and wsdl4j (Boot-managed)
· Docker (eclipse-temurin:21-jre base image) · kind + kubectl.

## Setup (Windows PowerShell)
```powershell
java -version ; mvn -v ; docker --version ; kind --version ; kubectl version --client
$bytes = New-Object byte[] 48
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$env:JWT_SECRET = [Convert]::ToBase64String($bytes)     # never commit this value
mvn -B -DskipTests clean package
java -jar service-b-seat-capacity\target\service-b-seat-capacity.jar     # terminal 1
java -jar service-a-enrolment\target\service-a-enrolment.jar              # terminal 2
```
Swagger UI: http://localhost:8080/swagger-ui.html · WSDL: http://localhost:8080/ws/availability.wsdl

## Token generation (dummy users, local only)
```powershell
$userToken  = .\scripts\new-token.ps1 -Role USER
$adminToken = .\scripts\new-token.ps1 -Role ADMIN
```
Tokens are HS256 JWTs; the service checks signature, expiry, issuer and audience. PUT/DELETE/reset require ADMIN.

## Tests
```powershell
mvn -B clean verify          # all tests of all modules
```
Covers REST CRUD, rule boundaries (5 vs 6 seats, duplicates), insufficient capacity, gRPC failures,
SOAP response and Fault, WebSocket notifications, JWT rejection and role restrictions, and unchanged state after rejections.

## Docker
```powershell
docker build -t scm-4134-seat-capacity-service:1.0.0 service-b-seat-capacity
docker build -t scm-4134-enrolment-service:1.0.0 service-a-enrolment
```

## Deployment (kind)
```powershell
.\scripts\build-test-deploy.ps1 -Version 1.0.0      # tests -> images -> load into kind -> deploy
kubectl -n scm-4134 port-forward svc/enrolment-service 8080:8080
```
A new `-Version` (for example 1.0.1) performs a rolling update. Logs are saved in `evidence/pipeline/`.

## Reset to the initial data
`POST /api/admin/reset` (ADMIN) resets Service B's capacity and Service A's enrolments.

## Evidence
Labelled logs/screenshots are in `evidence/` (api, security, soap, websocket, deployment, pipeline).

## Sources of external code
Libraries are used through Maven (see versions above). Structure follows the Spring Boot, Spring Web Services and
grpc-java documentation,Claude code was used as a helper to do this whole project because some of the requirements here is still new to me