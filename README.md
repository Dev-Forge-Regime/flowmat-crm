# flowmat-crm

> **정본 후보다.** CRM의 새 기능은 이 저장소에서만 만든다(2027-01-01부터, FlowMat의 `crm`은 고치지 않는다). 운영은 아직 FlowMat의 `crm`이 서비스하고, FlowMat ADR-079의 C4(이전·독립 배포) 승인 전에는 이 저장소를 운영에 쓰지 않는다.

FlowMat의 CRM-lite(거래처 담당자, 연락 기록과 다음 할 일, 영업 기회에서 견적까지)를 자기 DB로 혼자 도는 서비스로 옮긴 저장소다. 무엇을 옮겼고 외래 키를 어떻게 끊었는지, 전환 순서는 [ADR-001](docs/adr/ADR-001-extract-crm-from-flowmat.md)에 있다.

**지금 상태:** FlowMat `dev`의 `bc9e6140`(2027-01-01)까지의 `crm`을 모두 옮겼다(V152·V169·V190, 쪽으로 찾기와 단계 합계). 코드·스키마·이전 도구가 여기 있고 테스트가 돈다. **전환 전이다.** 운영에서 CRM 화면은 아직 FlowMat의 `crm` 모듈이 서비스한다.

## 구조

| 위치 | 내용 |
|---|---|
| `src/main/java/org/myweb/flowmat/crm/{api,application,domain,repository}` | FlowMat `modules/crm`에서 옮긴 API·서비스·엔티티. HTTP 계약은 FlowMat과 같다 |
| `src/main/java/org/myweb/flowmat/crm/flowmat` | FlowMat에 묻는 인터페이스(`PartnerQuery`, `ItemQuery`, `SalesOrderQuery`)와 HTTP 구현(`http/`) |
| `src/main/java/org/myweb/flowmat/crm/access` | 로그인한 사람과 프로젝트 권한의 인터페이스(`CurrentUser`, `ProjectAccess`). 지금은 FlowMat이 답하고 나중에 OIDC로 바꿀 수 있다 |
| `src/main/java/org/myweb/flowmat/crm/local` | ERP 없이 쓸 때의 최소 고객 기록([ADR-003](docs/adr/ADR-003-standalone.md)) |
| `src/main/java/org/myweb/flowmat/crm/migration` | FlowMat DB → 이 DB 데이터 이전 도구([절차](docs/migration.md)) |
| `src/main/resources/db/migration` | `V1`은 `crm_contact`, `opportunity`, `crm_activity`. `V2`는 기회의 확률과 품목 줄(`opportunity_line`), 쪽 색인. `V3`은 단독 모드의 `crm_customer`, `V4`는 기회가 바뀐 기록(`opportunity_change`), `V5`는 실주 사유의 구분, `V6`은 다시 보낸 요청이 만든 것(`create_request`), `V7`은 합친 담당자의 기록(`crm_contact_merge`), `V8`은 되풀이하는 할 일(`crm_activity`의 `repeat_*`), `V9`는 합친 고객의 기록(`crm_customer_merge`) |

FlowMat의 사용자·프로젝트·거래처·품목·수주는 FlowMat에 있다. 여기서는 id만 갖고, 누가 무엇을 할 수 있는지와 이름·상태는 FlowMat의 공개 API에 호출자의 토큰으로 묻는다.

## API

| 메서드 | 경로 |
|---|---|
| GET·POST | `/crm-contacts` (`projectId`, `partnerId`) |
| PUT | `/crm-contacts/{contactId}` |
| POST | `/crm-contacts/import`, `/crm-customers/import`(단독 모드만) (`rows`, `dryRun`) |
| POST | `/crm-contacts/merge` (`keptId`, `mergedId`, `choices`): 되돌리지 못한다 |
| GET | `/crm-contacts/{contactId}/merges` |
| GET·POST | `/crm-activities` (`projectId`, `partnerId`, `opportunityId`, 나눠 읽을 때 `limit`, `page`) |
| POST | `/crm-activities/{activityId}/done` (`followUp`), `/crm-activities/{activityId}/reschedule`, `/crm-activities/{activityId}/repeat` (`repeatEvery`: `week`, `two_weeks`, `month`, `three_months`, 그만둘 때 null) |
| GET | `/crm-follow-ups` (`projectId`) |
| GET·POST | `/opportunities` (`projectId`, `stage`, `open`) |
| GET | `/opportunities/search` (`projectId`, `stage`, `q`, `ownerId`, `limit`, `cursor`) |
| GET | `/opportunities/list` (`projectId`, `stage`, `q`, `ownerId`, `partnerId`, `closeFrom`, `closeTo`, `undated`, `sort`, `limit`, `page`) |
| POST | `/opportunities/bulk` (`deals`, `change`, `ownerId`·`expectedCloseOn`): 모두 고치거나 하나도 고치지 않는다 |
| GET | `/opportunities/forecast` (`projectId`, `ownerId`, `zone`) |
| GET | `/opportunities/lost-reasons` (`projectId`, `ownerId`) |
| GET | `/opportunities/totals` (`projectId`, `q`, `ownerId`) |
| GET·PUT | `/opportunities/{opportunityId}` |
| GET | `/opportunities/{opportunityId}/changes` |
| POST | `/opportunities/{opportunityId}/quote` |
| GET | `/crm-search` (`projectId`, `q`: 두 글자 이상) |
| GET | `/crm-settings`, `/crm-projects`, `/crm-partners`, `/crm-members` (`projectId`) |
| GET·POST·PUT | `/crm-customers` (단독 모드만) |
| POST | `/crm-customers/merge` (`keptId`, `mergedId`, `choices`, 단독 모드만): 되돌리지 못한다 |
| GET | `/crm-customers/{customerId}/merges`, `/crm-customers/{customerId}/holdings` (단독 모드만) |

`/crm-contacts`, `/crm-activities`, `/opportunities`, `/crm-customers`에 새로 만드는 POST는 `requestId`(100자까지)를 받는다. 같은 것을 다시 보내면 처음 만든 것을 답하고, 내용이 다르면 409다. 없으면 보낼 때마다 만든다.

모든 요청에 FlowMat의 `Authorization: Bearer <access token>`이 필요하다. 응답은 FlowMat과 같은 `{success, data, message}` 봉투다.

## 실행

설정의 모양은 [`.env.example`](.env.example)에 있다. 앱은 띄우면 Flyway가 바로 마이그레이션하므로 `CRM_DB_URL`에는 이 서비스 전용 DB만 준다. FlowMat의 개발 DB(5434)나 운영 DB를 주지 않는다.

```bash
CRM_DB_URL=jdbc:postgresql://localhost:5440/flowmat_crm CRM_DB_USERNAME=flowmat_crm CRM_DB_PASSWORD=... \
FLOWMAT_API_BASE_URL=http://localhost:8080/api ./gradlew bootRun
```

### 설치

서비스와 화면을 한 이미지로 짓는다. 자기 Postgres와 프록시까지 띄우는 예시는 [`deploy/`](deploy/compose.example.yaml), 설치·올리기·백업과 복원·멈췄을 때 볼 것은 [docs/install.md](docs/install.md)에 있다. 이 저장소는 아무 데도 배포하지 않는다.

```bash
docker build -t flowmat-crm:local . && scripts/try-install.sh   # 버리는 컨테이너로 설치·백업·복원을 해 본다
```

### ERP 없이(단독 모드)

`CRM_MASTER=local`로 띄우면 거래처 대신 이 서비스의 최소 고객 기록(이름, 사업자번호, 연락처)을 쓴다. 품목과 견적은 없다. 로그인과 프로젝트는 여전히 FlowMat에 묻는다. 쓰기 시작한 DB에서 값을 바꾸면 서비스가 뜨지 않는다([ADR-003](docs/adr/ADR-003-standalone.md)).

### 화면

화면은 `web/`에 있다([ADR-002](docs/adr/ADR-002-own-screens.md)). Node 22가 필요하다.

```bash
cd web && npm ci
npm run dev                       # http://localhost:5175. CRM은 8081, FlowMat은 8080에서 찾는다
```

- 다른 주소는 `CRM_API_TARGET`, `FLOWMAT_API_TARGET`으로 준다. 지을 때 `VITE_FLOWMAT_URL`은 로그인과 견적을 여는 FlowMat 화면의 주소다(없으면 같은 출처).
- FlowMat의 화면과 한 출처에 둘 때는 `CRM_WEB_BASE=/crm/`로 짓는다. 진짜 FlowMat에 붙여 보는 법은 [docs/real-flowmat.md](docs/real-flowmat.md)에 있다.
- FlowMat 없이 보려면 `node dev/fake-flowmat.mjs`를 8080에 띄우고, 브라우저 쿠키 `fake_user=owner`를 넣는다. 가짜 자료만 있다.

## 검사

```bash
./gradlew test jacocoTestCoverageVerification   # Docker 필요(Testcontainers). 줄 45%·분기 30% 이상
./gradlew test -Ptest.forks=4                   # 시험 JVM 넷을 나란히
./gradlew build -x test
```

```bash
cd web
npm run lint && npm run typecheck && npm test && npm run build
# 브라우저 시험: 먼저 ./gradlew bootJar. CRM_DB_URL·CRM_DB_USERNAME·CRM_DB_PASSWORD로 버리는 빈 Postgres를 준다
npm run test:e2e
```

CI는 `.github/workflows/backend.yml`, `web.yml`, 이미지를 짓고 설치를 해 보는 `image.yml`(어디에도 올리지 않는다), 작성자 표기를 보는 `commit-attribution.yml`이다. 일하는 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)에 있다. 검사를 끄거나 단정을 지워 초록을 만들지 않는다. 커버리지 기준을 낮추지 않는다.

## 테스트

| 테스트 | 보는 것 |
|---|---|
| `CrmIntegrationTest` | FlowMat의 CRM 시나리오 그대로, FlowMat을 `FakeFlowMat`으로 바꿔서 |
| `StandaloneIntegrationTest` | 단독 모드: 고객 기록, 기회를 수주까지, 다른 방식의 자료에서 뜨지 않기 |
| `OpportunitySearchIntegrationTest` | 기회를 쪽으로 찾기와 단계 합계를 모두 받은 목록과 대조 |
| `HttpAdaptersTest` | FlowMat처럼 답하는 HTTP 서버에 대한 어댑터의 토큰 전달·거절·실패 |
| `web/e2e` | 지은 화면과 실제 서비스로 보드·상세·담당자·할 일을 1280px와 390px에서 |
| `MigrationRehearsalTest` | 버리는 Postgres 둘로 스키마 비교, 복사·대조·멱등, 되돌리기 |
