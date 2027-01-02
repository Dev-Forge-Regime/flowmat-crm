# FlowMat의 CRM 데이터를 flowmat-crm DB로 옮기기

결정과 전환 순서는 [ADR-001](adr/ADR-001-extract-crm-from-flowmat.md) §4에 있다. 이 문서는 명령과 되돌리는 법이다.

> **운영 DB와 FlowMat 개발 DB(5434)에 붙는 일은 사람이 정확한 대상을 확인하고 승인한 뒤에만 한다.** 테스트와 CI는 Testcontainers의 버리는 DB만 쓴다(`MigrationRehearsalTest`). 운영 FlowMat DB에는 읽기 전용 계정으로만 붙는다.

## 1. 옮기는 것

| 표 | 기본 키 | 바깥을 가리키는 id(외래 키 없음) |
|---|---|---|
| `crm_contact` | `contact_id` | `project_id`, `partner_id`, `created_by`, `updated_by` |
| `opportunity` | `opportunity_id` | `project_id`, `partner_id`, `sales_order_id`, `owner_id`, `created_by`, `updated_by` |
| `opportunity_line` | `line_id` | `item_id` (+ 같은 DB의 `opportunity_id`) |
| `crm_activity` | `activity_id` | `project_id`, `partner_id`, `created_by` (+ 같은 DB의 `contact_id`, `opportunity_id`) |

id 값은 그대로 옮긴다. FlowMat의 프로젝트·거래처·품목·수주·사용자 id가 바뀌지 않으므로 옮긴 뒤에도 FlowMat API로 그대로 찾힌다. 쓰는 순서는 `crm_contact` → `opportunity` → `opportunity_line` → `crm_activity`이고, 비울 때는 거꾸로다.

`crm_customer`(단독 모드, V3) and `opportunity_change`(history, V4) are not copied: FlowMat has no such tables. `rollback` empties the history with its deals, and copying back to FlowMat leaves it behind. `create_request` (V6) is not copied either: it only guards requests sent again. Nor is `crm_contact_merge` (V7): after copying back, a merged contact is an ordinary switched-off one in FlowMat, and which it went into is known only here. `crm_customer_merge` (V9) belongs to the standalone customers and is empty on migrated data. The `repeat_*` columns of `crm_activity` (V8) stay behind too: in FlowMat a repeating step is an ordinary one that does not come again. So does `opportunity.lost_category` (V5); the reason in words is copied. Run this service with `CRM_MASTER=erp` on migrated data.

## 2. 준비

1. flowmat-crm 전용 DB와 계정을 만든다. 이름은 예시다.
   ```sql
   CREATE ROLE flowmat_crm LOGIN PASSWORD '...';
   CREATE DATABASE flowmat_crm OWNER flowmat_crm;
   ```
2. 서비스를 그 DB로 한 번 띄워 Flyway가 마이그레이션(V1, V2…)을 적용하게 한다(`.env.example`의 `CRM_DB_URL` 등). 앱은 띄우면 바로 마이그레이션하므로 **FlowMat의 DB를 `CRM_DB_URL`로 주지 않는다.**
3. FlowMat 운영 DB에 읽기 전용 계정을 만든다(DBA가 한다).
   ```sql
   CREATE ROLE crm_export LOGIN PASSWORD '...';
   GRANT CONNECT ON DATABASE flowmat TO crm_export;
   GRANT USAGE ON SCHEMA public TO crm_export;
   GRANT SELECT ON crm_contact, opportunity, opportunity_line, crm_activity TO crm_export;
   ```
4. 연결은 TLS로 한다(JDBC URL에 `?sslmode=require` 이상). 담당자 이름·전화·이메일은 개인정보다. 도구는 행 내용을 출력하지 않는다.

## 3. 실행

비밀번호는 환경 변수로만 준다. 명령줄·셸 기록에 남기지 않는다.

```bash
export CRM_MIGRATION_SOURCE_PASSWORD=...   # FlowMat 읽기 전용 계정
export CRM_MIGRATION_TARGET_PASSWORD=...   # flowmat-crm 계정
ARGS="--source-url=jdbc:postgresql://<flowmat-host>:5432/flowmat?sslmode=require --source-user=crm_export \
      --target-url=jdbc:postgresql://<crm-host>:5432/flowmat_crm?sslmode=require --target-user=flowmat_crm"

./gradlew migrateData -PmigrationArgs="verify $ARGS"   # 대조만. 아무것도 쓰지 않는다
./gradlew migrateData -PmigrationArgs="copy $ARGS"     # 복사한 뒤 대조
```

- `copy`는 기본 키로 upsert한다. 같은 행은 건드리지 않으므로 몇 번을 돌려도 결과가 같다(두 번째부터 "inserted or changed 0 row(s)"). FlowMat에서 바뀐 행만 다시 쓴다.
- 모든 쓰기는 한 트랜잭션이다. 중간에 실패하면 대상은 실행 전 그대로다.
- 대상에만 있는 행은 지우지 않고 `only in target`으로 보고한다. 하나만 다르다: 원본에 있는 기회의 품목 줄은 원본의 것으로 바꾼다(`removed N replaced row(s)`). FlowMat이 줄을 고칠 때마다 새 id로 다시 쓰기 때문이다.
- 원본이 FlowMat V169보다 앞이면 `opportunity_line`이 없어 거절한다.
- 원본과 대상이 같은 URL이거나, 어느 쪽에 crm 표가 없으면 아무것도 하지 않고 거절한다(종료 코드 2).

### 출력과 판정

```
copy: crm_contact inserted or changed 1 row(s)
...
table         measure                source                             target                             ok
crm_contact   rows                   1                                  1                                  yes
crm_contact   active                 1                                  1                                  yes
crm_contact   sum(version)           0                                  0                                  yes
crm_contact   checksum               5666840823cbc7fbddae8a67b1810678   5666840823cbc7fbddae8a67b1810678   yes
opportunity   rows                   1                                  1                                  yes
opportunity   sum(expected_amount)   5000                               5000                               yes
...
only in target: crm_activity 0
result: the two databases agree
```

| 표 | 대조하는 것 |
|---|---|
| `crm_contact` | 건수, 켜진 담당자 수, 판 합계, 체크섬 |
| `opportunity` | 건수, 예상 금액 합계(원), 확률 합계, 수주 단계 수, 견적이 이어진 수, 판 합계, 체크섬 |
| `opportunity_line` | 건수, 수량 × 단가의 합계, 체크섬 |
| `crm_activity` | 건수, 열린 할 일 수, 끝난 할 일 수, 체크섬 |

체크섬은 기본 키 순서로 모든 칼럼을 글자로 이어 붙인 md5다(두 쪽 모두 UTC로 읽는다). 하나라도 `NO`이거나 `only in target`이 0이 아니면 종료 코드는 1이다. 전환(ADR-001 §4의 6단계)은 종료 코드 0일 때만 한다.

## 4. 전환 당일

1. CRM 경로(`/crm-contacts`, `/crm-activities`, `/crm-follow-ups`, `/opportunities`)의 POST·PUT을 프록시에서 막는다.
2. `copy` → 종료 코드 0을 확인한다. 출력은 변경 기록에 붙인다.
3. 프록시에서 네 경로를 flowmat-crm으로 보낸다. 쓰기 막음을 푼다.
4. 화면에서 기회 하나를 열어 이은 견적의 번호·상태가 보이는지, 담당자를 하나 고칠 수 있는지 본다.

## 5. 되돌리기

**전환 전(1~5단계 어디서든).** FlowMat은 아무것도 바뀌지 않았다(원본은 읽기만 했다). 새 DB를 비우면 끝이다.

```bash
./gradlew migrateData -PmigrationArgs="rollback $ARGS"
```

**전환 뒤(지켜보는 기간).** 새 DB에 그동안 쓴 행이 있다. `rollback`은 이것을 지우지 않으려고 거절한다("written after cutover"). 전환 전인데 거절하면 마지막 `copy` 뒤 FlowMat에서 품목 줄이 바뀐 것이다. `copy`를 한 번 더 한 뒤 한다.

1. 프록시에서 CRM 경로의 쓰기를 막는다.
2. 새 DB의 행을 FlowMat으로 거꾸로 복사한다. 같은 도구에 원본과 대상을 바꿔 준다. 이때 FlowMat 쪽은 쓰기 계정이 필요하다(사람의 별도 승인). FlowMat의 `project` 외래 키는 그대로 있으므로, FlowMat에 없는 프로젝트를 가리키는 행이 있으면 복사 전체가 실패하고 FlowMat은 그대로다.
   ```bash
   ./gradlew migrateData -PmigrationArgs="copy --source-url=<crm-url> --source-user=flowmat_crm --target-url=<flowmat-url> --target-user=<flowmat-writer>"
   ```
   종료 코드 0(두 DB가 같음)을 확인한다.
3. 프록시의 CRM 경로를 FlowMat으로 되돌리고 쓰기 막음을 푼다.
4. 필요하면 새 DB를 `rollback`으로 비운다(이제 거절하지 않는다). `--force`는 새 DB에만 있는 행을 버려도 된다고 사람이 정했을 때만 쓴다.

## 6. 리허설

`MigrationRehearsalTest`가 CI마다 같은 일을 버리는 Postgres 둘에서 한다. FlowMat의 V152·V169·V190(사본: `src/test/resources/flowmat-fixture/`)으로 원본을, 이 저장소의 Flyway로 대상을 만들고, 담당자 700, 기회 120, 품목 줄 300, 연락 900행(한 번에 쓰는 500행보다 많게)을 넣어 다음을 본다.

- 두 스키마가 `project` 외래 키만 빼고 같다.
- `copy` 뒤 일치, 다시 돌리면 0건, 원본의 체크섬이 그대로.
- 원본이 바뀌면 다음 `copy`가 그 행만 쓴다. 바뀐 기회의 옛 줄은 없어진다.
- 대상에만 있는 행이 보고되고, `rollback`이 거절되며, 거꾸로 복사한 뒤에는 `rollback`이 된다.
- 대상이 거절하는 행이 있으면 대상은 실행 전 그대로다.

운영 데이터로 리허설할 때는 운영 DB의 백업을 버리는 DB에 복원해 원본으로 쓴다. 운영 DB 자체에서 리허설하지 않는다.
