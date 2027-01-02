# ADR-001: FlowMat의 crm 모듈을 flowmat-crm으로 옮기고, 자기 DB로 혼자 돌게 한다

작성일: 2026-12-05

## 상태

> **정본 후보다(2027-01-01).** 새 기능은 이 저장소에서만 만든다. FlowMat ADR-079의 C4(이전·독립 배포) 승인 전에는 운영에 쓰지 않는다. 2026-12-05의 리허설을 FlowMat `dev`의 `bc9e6140`까지 맞춘 것이 [§6](#6-리허설-뒤의-변경2027-01-01)이다.

**Accepted (2026-12-05).** 코드·스키마·데이터 이전 도구를 이 저장소로 옮겼다. **전환(cutover)은 하지 않았다.** FlowMat은 지금도 자기 `crm` 모듈로 CRM 화면을 서비스한다. 운영 DB의 데이터 이전과 라우팅 전환은 사람이 정확한 대상을 확인하고 따로 승인한 뒤 [이전 절차](../migration.md)대로 한다.

근거 문서(FlowMat 저장소): ADR-049(한 제품 안에서 뗄 수 있게 만들고, 신호가 오면 뗀다), ADR-060(CRM-lite), ADR-059(에디션), `modules.yml`의 `crm` 항목, `docs/architecture/extraction-candidates.md`.

## 배경

- FlowMat의 `crm`은 ADR-049 결정 1에 따라 처음부터 뗄 수 있게 만든 모듈이다. 거래처는 `partner_id`, 견적은 `sales_order_id`로만 가리키고, 다른 모듈에는 공개 계약(`PartnerQuery`, `SalesOrderQuery`, `ProjectAccess`)으로만 닿는다.
- DB에서 crm 표가 밖으로 거는 외래 키는 `project(project_id)` 하나였다(V152, 세 표 모두). `partner`·`sales_order`·`users`로 가는 외래 키는 처음부터 없고 id 값만 있다(`partner_id`, `sales_order_id`, `owner_id`, `created_by`, `updated_by`).
- crm을 아는 모듈은 없다(sales는 crm을 모른다). 그래서 crm만 떼어도 FlowMat 안의 다른 코드는 바뀌지 않는다.

## 결정

### 1. 무엇을 옮겼나

| FlowMat | flowmat-crm |
|---|---|
| `flowmat_backend/modules/crm` (엔티티 3, 저장소 3, `CrmService`, `CrmController`, DTO 7) | `src/main/java/org/myweb/flowmat/crm/**` — 동작과 HTTP 계약(경로·요청·응답·오류 봉투)은 그대로 |
| `V152__crm.sql` (`crm_contact`, `opportunity`, `crm_activity`) | `V1__crm.sql` — 세 표의 현재 모양을 한 파일로. FlowMat의 이력 파일을 복사하지 않았다 |
| `CrmIntegrationTest` (실제 Postgres) | 같은 이름의 테스트, FlowMat을 가짜로 바꿔 같은 시나리오 + 거절 경우 |
| 공통 코드(`ApiResponse`, `BusinessException`, `ErrorCode`, `StorableText`, `IdGenerator`) | `crm.global`에 필요한 만큼만 복사. FlowMat과 같은 상태 코드·메시지 |

옮기지 않은 것:

- **프런트(`src/entities/crm`, `src/pages/crm`)는 FlowMat에 둔다.** ([ADR-002](ADR-002-own-screens.md)가 바꿨다: 화면은 이 저장소에 새로 만든다.) 이 저장소에는 프런트 골격이 없고, CRM 화면은 FlowMat의 셸·인증·i18n·`httpClient`와 수주 화면(`SalesOrdersRoute`의 "견적 쓰기"→`linkQuote`), 개요 화면(`overviewModel`)에 묶여 있다. 화면을 옮기면 FlowMat 화면 둘을 같이 고쳐야 하고, 얻는 것은 없다. 전환은 API 주소만 바꾸는 것으로 한다(결정 4).
- FlowMat의 `ModuleBoundaryTest`·`ModuleCatalogDataTest`가 보던 규칙은 이 저장소에서는 구조로 지켜진다(다른 모듈의 코드가 classpath에 없다).

### 2. 외래 키를 어떻게 끊었나

- `V1__crm.sql`의 `project_id`는 `varchar(50) NOT NULL`이고 외래 키가 없다. 다른 칼럼·CHECK·UNIQUE·인덱스는 FlowMat V152와 같다.
- crm 표끼리의 외래 키(`crm_activity → crm_contact`, `crm_activity → opportunity`)는 같은 DB 안이라 남겼다.
- `MigrationRehearsalTest.theTargetSchemaIsFlowMatsLessItsForeignKeyToProject`가 FlowMat의 V152로 만든 DB와 이 저장소의 V1로 만든 DB를 칼럼·제약·인덱스·외래 키 단위로 비교한다. 차이는 `project`로 가는 외래 키 셋뿐이어야 한다. V152 사본은 `src/test/resources/flowmat-fixture/`에 있다.
- 외래 키가 하던 일(없는 프로젝트를 가리키지 않기)은 FlowMat의 API가 대신한다. 모든 읽기·쓰기는 먼저 그 프로젝트의 접근 확인을 FlowMat에 묻고, 없는 프로젝트면 404로 거절한다.
- 프로젝트가 FlowMat에서 지워져도 crm 행은 남는다(FlowMat에서도 프로젝트는 지우지 않고 `deleted_yn`으로 끈다). 그 프로젝트의 crm 행은 FlowMat이 404를 주므로 아무도 읽지 못한다.

### 3. FlowMat의 공개 계약을 HTTP 어댑터로

`crm.flowmat` 패키지의 인터페이스 셋이 FlowMat의 공개 계약 자리다. `CrmService`는 이 인터페이스만 안다.

| 인터페이스 | HTTP 구현 | FlowMat API |
|---|---|---|
| `ProjectAccess` | `HttpProjectAccess` | `GET /users/me`(호출자 id), `GET /projects/{id}/edition`(읽기 권한 + 에디션의 ERP 켜짐, ADR-059), `GET /project-members?projectId=`(쓰기: owner·editor) |
| `PartnerQuery` | `HttpPartnerQuery` | `GET /partners/{id}`, `GET /partners?projectId=` |
| `SalesOrderQuery` | `HttpSalesOrderQuery` | `GET /sales-orders/{id}` |

- (2027-01-01, [ADR-003](ADR-003-standalone.md): `ProjectAccess` moved to `crm.access`, and who is signed in is its own interface, `CurrentUser`.)
- **인증은 FlowMat이 한다.** 이 서비스는 JWT를 검증하지 않고, 받은 `Authorization: Bearer` 헤더를 FlowMat에 그대로 보낸다(`CallerToken`, `FlowMatClient`). JWT 비밀값을 이 서비스에 나눠 주지 않아도 된다. 토큰은 `FLOWMAT_API_BASE_URL` 한 곳으로만 간다.
- FlowMat의 401·403·404는 같은 상태와 FlowMat의 메시지로 돌려준다. 그 밖의 응답, 봉투가 아닌 본문, 시간 초과는 502(`BAD_GATEWAY`)다. 연결 2초, 읽기 5초가 기본이다.
- 다른 프로젝트의 거래처·수주이거나 FlowMat이 404·403을 주면 "없음"으로 본다(FlowMat의 `find(projectId, id)`와 같은 뜻).
- 한 요청 안에서는 호출자 id, 읽기 확인, 프로젝트의 거래처 목록을 기억해 다시 묻지 않는다.
- 테스트는 인터페이스를 가짜로 바꾼다. `CrmIntegrationTest`는 `FakeFlowMat`(메모리)을 `@Primary` 빈으로 쓰고, `HttpAdaptersTest`는 FlowMat처럼 답하는 JDK `HttpServer`에 실제 HTTP 구현을 붙여 토큰 전달·거절·실패를 본다.

알려진 차이(받아들인 것):

- FlowMat은 `project.owner_id`인 사람을 멤버 목록과 상관없이 owner로 본다. 여기서는 멤버 목록의 역할로 본다. FlowMat은 프로젝트를 만들 때 owner를 멤버로 넣으므로 보통 같다. 소유자 이전 기능이 생기면 FlowMat에 "내 역할" API(`resolveCurrentUserRole`)를 공개하고 그것으로 바꾼다.
- 기회 목록은 견적이 이어진 기회마다 `GET /sales-orders/{id}`를 부른다(FlowMat 안에서도 기회마다 조회했다). 느려지면 FlowMat에 여러 id를 한 번에 읽는 API를 더한다.
- FlowMat이 멈추면 CRM의 모든 요청이 502다. 같은 VM에서 도는 동안에는 FlowMat이 멈추면 화면도 멈추므로 따로 대비하지 않는다.

### 4. 전환(cutover) 순서

자세한 명령은 [이전 절차](../migration.md)에 있다. 각 단계는 앞 단계가 끝나야 시작한다.

1. **준비.** flowmat-crm 전용 DB와 계정을 만들고 서비스를 한 번 띄워 V1을 적용한다(FlowMat의 운영 DB와 같은 클러스터여도 DB와 계정은 따로). FlowMat 쪽은 바뀌지 않는다.
2. **리허설.** 운영 DB의 백업을 버리는 DB에 복원해 그것을 원본으로 `copy` → `verify`가 일치하는지 본다(이 저장소의 `MigrationRehearsalTest`가 같은 일을 CI에서 한다).
3. **미리 복사(선택, 여러 번).** 운영 FlowMat DB를 **읽기 전용 계정**으로 원본 삼아 `copy`한다. FlowMat은 계속 쓰고, 그 사이의 변경은 다음 `copy`가 따라잡는다(멱등 upsert).
4. **쓰기 멈춤.** 점검 시간을 알리고 CRM 경로(`/crm-contacts`, `/crm-activities`, `/crm-follow-ups`, `/opportunities`)의 쓰기(POST·PUT)를 프록시에서 막는다.
5. **마지막 복사와 대조.** `copy` 후 `verify`가 종료 코드 0(건수·합계·체크섬 모두 일치, 새 DB에만 있는 행 0)이어야 한다. 아니면 멈추고 4단계를 풀어 원래대로 둔다.
6. **라우팅 전환.** 리버스 프록시에서 위 네 경로를 flowmat-crm으로 보낸다(같은 출처라 CORS와 프런트 변경이 필요 없다 — 권장). 다른 출처로 띄워야 하면 FlowMat 프런트의 CRM API 기준 주소만 바꾸는 변경(`entities/crm/api/useCrm.ts`가 쓰는 `httpClient`의 base URL을 CRM용으로 분리)과 이 서비스의 CORS 설정을 같이 한다. 쓰기 막음을 푼다.
7. **지켜보기.** FlowMat의 crm 표는 지우지 않고 그대로 둔다(읽기 전용). 이 기간의 되돌리기는 [이전 절차 §5](../migration.md#5-되돌리기)대로: 라우팅을 되돌리고, 새 DB에서 생긴 행을 같은 도구로 FlowMat에 거꾸로 복사한다.
8. **정리(별도 승인).** FlowMat에서 `crm` 모듈·화면 라우트·표를 지우는 마이그레이션과 `modules.yml` 갱신. 이번 변경에는 들어 있지 않다.

### 5. 데이터 이전 도구

- `CrmDataMigration`(`./gradlew migrateData`): `copy`·`verify`·`rollback`.
- 원본은 읽기 전용 세션(`default_transaction_read_only`)으로만 연다. 대상 쓰기는 기본 키 upsert를 한 트랜잭션에서 하므로 다시 돌려도 바뀌는 것이 없고, 실패하면 대상은 그대로다. 대상에만 있는 행은 지우지 않고 보고한다.
- 대조: 표마다 건수, 켜진 담당자 수, 예상 금액 합계, 수주·견적 수, 판(version) 합계, 열린·끝난 할 일 수, 모든 칼럼의 체크섬(md5). 하나라도 다르면 종료 코드 1이다. 개인정보인 행 내용은 출력하지 않는다.
- `rollback`은 대상의 crm 표를 비운다. 원본에 없는 행(전환 뒤에 쓴 것)이 있으면 `--force` 없이는 거절한다.
- 비밀번호는 명령줄이 아니라 환경 변수(`CRM_MIGRATION_SOURCE_PASSWORD`, `CRM_MIGRATION_TARGET_PASSWORD`)로 받는다.

### 6. 리허설 뒤의 변경(2027-01-01)

2026-12-05 뒤 FlowMat `crm`에서 바뀐 것은 셋이고 모두 옮겼다.

| FlowMat | 여기 |
|---|---|
| V169(2026-12-18): 기회의 확률과 품목 줄(`opportunity_line`), 예측 금액(FlowMat ADR-060 결정 8) | `V2__opportunity_lines.sql`, `OpportunityLine`, 요청·응답의 `probability`·`lines`·`weightedAmount` |
| 문서 번호의 차례(2026-12-25, `DocumentNumbers`) | `crm.global.DocumentNumbers` |
| V190(2026-12-26): `/opportunities/search`, `/opportunities/totals`, `open`(FlowMat ADR-103) | `OpportunitySearchService`, `crm.global.paging`, V2의 `idx_opportunity_page` |

- **품목은 `ItemQuery`로 묻는다.** HTTP 구현은 `GET /items?projectId=`와 `GET /units`를 한 요청에 한 번만 부른다. 줄이 없는 기회만 있으면 부르지 않는다.
- **품목의 알려진 차이 둘(받아들인 것).** FlowMat은 줄을 저장하는 동안 품목 행을 잡지만 HTTP로는 잡지 못한다. 그 사이 품목이 지워지면 지워진 품목을 가리키는 줄이 남을 수 있다. 지워진 품목의 코드와 이름은 `GET /items/lookup`으로 묻는다(FlowMat API 2.34.0부터). 단위는 거기에 없어 비고, 더 낡은 FlowMat에서는 `itemId`만 남는다.
- **거래처 목록은 끈 거래처까지 받는다**(`includeInactive=true`). 리허설은 이것을 빼먹어, 끈 거래처의 기회에 이름이 비었다.
- **FlowMat API의 주소는 `/api`까지다.** FlowMat은 `/api` 아래에서 돈다(`server.servlet.context-path`). 리허설의 `.env.example`에는 이것이 빠져 있어, 그대로 쓰면 모든 물음이 404였다.
- **이전 도구는 기회의 줄을 기회와 함께 바꾼다.** FlowMat은 줄을 고칠 때마다 지우고 새 id로 다시 쓴다. 그래서 `copy`는 원본에 있는 기회의 줄 가운데 원본에 없는 것을 대상에서 지우고 나서 쓴다. 대상에만 있는 기회와 그 줄은 지우지 않는다.

## 결정하지 않은 것

- 전환 날짜와 점검 시간: 사람이 정한다.
- FlowMat 프런트를 다른 출처의 CRM 서비스로 보낼지(결정 4의 6단계 대안): 배포 구성(`devforge-deploy`)을 정할 때.
- 영업 단위(partner·sales·billing)를 함께 뗄지: FlowMat ADR-049 결정 4의 신호가 올 때. `extraction-candidates.md`는 영업 단위를 함께 떼는 것을 후보로 적었다. 이번에는 다른 모듈이 crm을 모르는 덕에 crm만 먼저 옮겼다. partner·sales를 옮길 때는 같은 방식(공개 API 어댑터)을 쓴다.
- 담당자 개인정보의 보관 기간(FlowMat ADR-060에서 미정): 법률 검토(사람).

## 확인

- `CrmIntegrationTest`(Testcontainers Postgres, 가짜 FlowMat): FlowMat의 시나리오 그대로(담당자 판 충돌·끄기, 연락 기록과 할 일, 기회 단계와 실주 사유, 견적 잇기와 거절, 보기 권한의 쓰기 거절) + 401·403·404·400 거절, 바깥으로 가는 외래 키가 없음.
- `HttpAdaptersTest`: 토큰 전달, 요청 안 기억, viewer 쓰기 거절, ERP가 꺼진 에디션 거절, FlowMat의 401·403·404와 메시지, 500·봉투 아닌 본문·연결 실패의 502, 다른 프로젝트의 거래처·수주는 없음.
- `MigrationRehearsalTest`(버리는 Postgres 둘): 스키마 비교, 복사·대조·재실행 0건, 원본 불변, 전환 전 변경 따라잡기, 대상에만 있는 행의 보고와 `rollback` 거절, 거꾸로 복사 후 `rollback`, 실패한 복사의 대상 불변, 잘못된 실행 거절.
- CI: `.github/workflows/backend.yml`이 `test jacocoTestCoverageVerification`(줄 45%·분기 30% 이상)을 돈다.
