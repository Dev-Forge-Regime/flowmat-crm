# 벤치마킹: Salesforce Sales Cloud, HubSpot, Pipedrive

작성일: 2027-01-01. 모든 링크를 본 날짜도 2027-01-01이다.

## 읽는 법

- **기준:** 한국의 작은 제조업체 영업 담당자가 날마다 쓰는 일이다. 몇 명이 몇십 개의 거래를 다루고, 전화와 방문이 많고, 견적은 품목·수량·단가로 쓴다.
- **자료:** 세 회사의 공개 도움말과 학습 자료만 썼다. 가입하거나 제품을 써 보지 않았다. 화면·문구·코드를 옮기지 않는다.
- **원문을 열어 보지 못했다.** 작업 환경의 네트워크가 세 회사의 도움말 사이트를 막는다. 아래 사실은 그 사이트로 한정한 검색이 돌려준 요약에서 확인한 것이다. 요약이 빠뜨린 조건이나 그 뒤 바뀐 내용이 있을 수 있다. 요금제별 제한도 바뀌기 쉽다. 결정의 근거로 더 쓰기 전에 원문을 열어 확인한다.
- **"확인 못 함"**은 그 제품에 기능이 없다는 뜻이 아니다.

세 제품을 고른 까닭: Pipedrive는 작은 영업팀의 단계 보드와 다음 연락을 중심에 두어 기준에 가장 가깝다. HubSpot은 할 일과 연락 기록을, Salesforce는 예측·담당자 이전·중복 규칙을 참고하기 좋다. 바꿀 까닭은 찾지 못했다. 국내에서 만나는 제품은 [둘째 비교](#둘째-비교-국내에서-만나는-제품)에 따로 적었다. 사업자번호처럼 국내에만 있는 일은 우리 판단으로 적었고 그렇게 표시했다.

## 비교

"지금 우리"는 비교를 시작할 때의 모습, 곧 FlowMat에서 옮긴 `crm`의 API와 FlowMat에 있던 화면이다. 그 뒤 만든 것은 "만든 것"에 있다.

### 1. 영업 단계 보드

| | 내용 |
|---|---|
| 그 제품들 | Salesforce는 칸반에서 카드를 다음 단계의 칸으로 끌어 옮기고([S1]), 단계별 합계가 저절로 바뀐다([S2]). 카드에 알림이 뜬다([S2]). HubSpot은 단계 합계에 확률을 곱한 금액을 보인다([H1]). Pipedrive는 다음 활동의 상태로 카드 차례를 정한다: 지난 것, 오늘 것, 활동이 없는 것, 앞으로의 것([P1]) |
| 지금 우리 | 단계별 목록과 합계, 예측 금액. 단계는 고르기 상자로 바꾼다. 다음 할 일은 카드에 보이지 않는다 |
| 가져올 것 | 끌어서 옮기기. 키보드로 옮기기(세 제품에서는 확인 못 함, 우리 기준으로 넣는다). 카드에 다음 할 일의 상태를 글자로 보이기 |
| 안 할 것 | 칸과 카드의 항목을 사용자가 꾸미기. 몇 명이 쓰는 팀에는 설정이 일이 된다. 단계 이름 바꾸기도 미룬다. FlowMat과 나누는 계약의 값이다 |

### 2. 멈춘 거래

| | 내용 |
|---|---|
| 그 제품들 | Pipedrive는 단계마다 정한 기간이 지나도록 손대지 않은 거래를 보드에서 붉게 보인다. 새 활동을 잡거나 내용을 고치면 풀린다([P2]) |
| 지금 우리 | 없다. 오래 연락하지 않은 거래를 눈으로 찾는다 |
| 가져올 것 | 마지막 연락 뒤 며칠인지와, 다음 할 일이 없는 거래의 표시. 색만으로 알리지 않고 글자도 쓴다. 처음에는 기간을 하나로 정한다(14일, 우리 판단) |
| 안 할 것 | 단계마다 기간 정하기. 쓰면서 필요가 보이면 더한다 |

### 3. 연락 기록과 시간순 보기

| | 내용 |
|---|---|
| 그 제품들 | HubSpot은 기록마다 전화·만남·메일·할 일·메모의 시간순 목록을 두고 손으로도 적는다([H2]). Salesforce는 앞으로 할 일과 지난 활동을 나누고, 끝낸 할 일은 달별로 묶인 지난 활동으로 간다([S3]) |
| 지금 우리 | 전화·만남·메일·방문·메모를 날짜, 담당자, 요약과 함께 적는다. 다음 할 일도 같이 적는다. 기록은 고치지 않는다 |
| 가져올 것 | 기회 상세에서 앞으로 할 일과 지난 일을 나눠 보이기, 지난 일을 달별로 묶기 |
| 안 할 것 | 메일·전화 연동, 통화 녹음. 외부 서비스와 비용, 개인정보 검토가 필요하다. 여기에 적기만 한다 |

### 4. 오늘 할 일

| | 내용 |
|---|---|
| 그 제품들 | HubSpot은 오늘이 기한이고 내게 맡겨진 끝나지 않은 할 일을 기본 보기로 주고, 지난 것과 내일 것으로 바꿔 볼 수 있다([H3], [H4]). Pipedrive는 다음 활동을 카드에서 바로 끝내거나 새로 잡는다([P3]) |
| 지금 우리 | 끝내지 않은 할 일을 날짜순으로 보인다. 맡은 사람이 따로 없고, 날짜를 바꿀 수 없다 |
| 가져올 것 | 지남·오늘·앞으로·날짜 없음으로 나누기. 할 일을 끝낼 때 다음 할 일을 바로 적기. 미루기(날짜만 바꾸기). 내 것만 보기 |
| 안 할 것 | 할 일을 줄줄이 넘기는 대기열 화면. 하루 할 일이 몇 개인 사람에게는 목록으로 된다 |

### 5. 맡은 사람

| | 내용 |
|---|---|
| 그 제품들 | Salesforce는 거래처의 맡은 사람을 바꾸면 그 사람의 열린 기회도 함께 옮긴다([S4]) |
| 지금 우리 | 기회를 만든 사람이 맡은 사람이 되고 바꿀 수 없다 |
| 가져올 것 | 기회의 맡은 사람 바꾸기, 내 기회만 보기. 퇴사나 담당 변경이 있으면 바로 필요하다 |
| 안 할 것 | 지역·팀별 자동 배정, 실적 나누기 |

### 6. 금액, 품목, 확률, 예측

| | 내용 |
|---|---|
| 그 제품들 | Salesforce는 품목이 있으면 금액이 그 합계가 되고([S5]), 단계가 확률과 예측 구분을 정하되 고칠 수 있다([S5], [S6]). HubSpot도 단계를 옮기면 확률이 바뀌고, 손으로 고친 확률은 그대로 둔다([H1], [H5]). Pipedrive는 거래를 날짜 칸으로 묶어 열린 금액, 따낸 금액, 둘의 합을 보인다([P4]) |
| 지금 우리 | 품목·수량·단가 줄과 합계, 확률, 예측 금액이 있다. 확률은 손으로만 적는다. 달별로 볼 수 없다 |
| 가져올 것 | 예상 마감 달별 예측(열린 금액, 예측 금액, 수주 금액). 마감일이 지난 열린 기회 따로 보이기 |
| 안 할 것 | 예측 구분과 승인 단계, 점수로 확률을 짐작하기. 단계가 확률을 저절로 바꾸는 것도 하지 않는다. 회사마다 값이 다르고, 적지 않은 확률을 적은 것처럼 보이게 한다 |

### 7. 실주 사유

| | 내용 |
|---|---|
| 그 제품들 | Pipedrive는 사유를 글로 적거나, 관리자가 정한 목록에서 고르게 하고, 보고서에서 사유로 거른다([P5]). HubSpot은 실주 사유를 기본 항목으로 둔다([H6]) |
| 지금 우리 | 실주에는 사유가 꼭 있어야 한다. 글로만 적어 모아 보기 어렵다 |
| 가져올 것 | 정해 둔 구분(가격, 납기, 사양, 경쟁사, 고객 사정, 기타)과 자세한 글. 구분별 건수와 금액. 구분은 우리 판단이다 |
| 안 할 것 | 사유 목록을 사용자가 고치기. 기타와 글로 충분한지 먼저 본다 |

### 8. 바뀐 기록

| | 내용 |
|---|---|
| 그 제품들 | Salesforce의 기회 항목 설명에는 금액과 마감일이 마지막으로 바뀐 때를 담는 것이 있다([S5]). 단계와 맡은 사람의 이력은 확인 못 함 |
| 지금 우리 | 마지막으로 고친 사람과 때만 남는다. 마감일을 몇 번 미뤘는지 알 수 없다 |
| 가져올 것 | 단계, 금액, 마감일, 맡은 사람이 바뀐 기록을 시간순 목록에 함께 보이기 |
| 안 할 것 | 모든 항목의 이력, 되돌리기 |

### 9. 가져오기와 중복

| | 내용 |
|---|---|
| 그 제품들 | Pipedrive는 엑셀·CSV의 열을 항목에 맞추고, 실패한 줄을 까닭과 함께 따로 준다([P6]). 사람은 이름과 전화·메일·회사 가운데 하나가 같으면, 회사는 이름과 주소가 같으면 중복으로 본다([P7]). 합친 것은 되돌리지 못한다([P8], HubSpot도 같다 [H7]). Salesforce는 규칙에 맞는 중복을 막거나 알린다([S7]) |
| 지금 우리 | 없다. 고객은 FlowMat에서 만들고, 담당자는 하나씩 적는다 |
| 가져올 것 | 담당자와 최소 고객 기록의 CSV 가져오기: 먼저 미리 보고, 실패한 줄과 까닭을 보이고, 모두 넣거나 하나도 넣지 않는다. 고객은 사업자번호가 같으면, 담당자는 같은 고객에서 이름과 전화 또는 메일이 같으면 중복으로 알린다. 사업자번호 기준은 우리 판단이다 |
| 안 할 것 | 합치기(가져오기와 함께는). 되돌릴 수 없고, 고객의 원본이 ERP인 프로젝트에서는 ERP가 할 일이다. 담당자 합치기는 "다음 다섯"의 5번이다 |

### 10. 단계로 넘어갈 조건

| | 내용 |
|---|---|
| 그 제품들 | Pipedrive와 HubSpot은 단계마다 꼭 채울 항목을 정할 수 있다([P9], [H8]). Pipedrive는 높은 요금제의 기능이다([P9]) |
| 지금 우리 | 실주 사유만 꼭 있어야 한다 |
| 가져올 것 | 없다 |
| 안 할 것 | 단계별 필수 항목과 승인. 작은 팀에서는 기록을 미루게 만든다. 멈춘 거래와 빠진 할 일을 보이는 것(2번)으로 대신한다 |

## 만든 것

2027-01-01에 정한 차례대로 모두 만들었다. 먼저 이 저장소의 화면(단계 보드, 기회 상세, 담당자, 오늘 할 일)과 단독 모드를 만들었고, 보드의 끌어 옮기기와 키보드로 옮기기, 시간순 보기, 할 일 나누기는 그 화면에 들어 있다(#3, #4). 그다음이 이 일곱이다.

| 차례 | 만든 것 | 까닭 | 비교 | PR |
|---|---|---|---|---|
| 1 | 멈춘 거래와 다음 할 일이 없는 거래의 표시 | 날마다 보드를 열 때 무엇부터 할지 바로 안다. 있는 기록만으로 된다 | 1, 2 | #6 |
| 2 | 할 일 미루기, 끝내면서 다음 할 일 적기 | 전화 한 통마다 쓰는 일이다 | 4 | #7 |
| 3 | 맡은 사람 바꾸기와 내 것만 보기 | 둘 이상이 쓰기 시작하면 바로 필요하다 | 5 | #8 |
| 4 | 단계·금액·마감일·맡은 사람이 바뀐 기록 | 늦게 만들수록 그 전의 기록이 없다. 5번과 6번이 쓴다 | 8 | #9 |
| 5 | 마감 달별 예측 | 월 회의 때 쓴다 | 6 | #10 |
| 6 | 실주 사유의 구분과 집계 | 가격인지 납기인지 모아 본다 | 7 | #11 |
| 7 | 담당자·고객의 CSV 가져오기와 중복 알림 | 처음 쓰는 날의 일이다. 날마다 쓰는 일은 아니라서 뒤에 둔다 | 9 | #12 |

실제 영업 담당자가 써 본 적은 아직 없다. 위의 까닭은 모두 짐작이고, 써 본 사람의 말이 나오면 그것이 아래 차례보다 앞선다.

## 다음 다섯

세 제품을 날마다 쓰던 사람이 여기로 오면 가장 아쉬워할 것을, 얼마나 자주 아쉬울지로 늘어놓았다. 차례는 우리 판단이다.

| 차례 | 만들 것 | 그 제품들 | 지금 우리 | 까닭 |
|---|---|---|---|---|
| 1 (만듦) | 한 칸에서 모두 찾기: 기회, 거래처, 담당자(전화번호로도), 연락 기록의 글 | Pipedrive의 찾기는 거래·사람·회사·활동을 함께 찾고, 메모의 글로도 찾으며, 이어진 기록도 보인다([P10]) | 화면마다 따로 찾는다. 연락 기록의 글은 찾을 수 없다 | 전화가 울릴 때마다 쓴다. 누구이고 어떤 거래인지 통화가 시작되기 전에 나와야 한다 |
| 2 (만듦) | 기회 목록: 거르기, 차례 바꾸기, 여럿을 골라 맡은 사람과 마감일 바꾸기, CSV로 내보내기 | Pipedrive는 목록에서 거르고 여럿을 한꺼번에 고치며([P11]) 거른 결과를 내보낸다([P12]). Salesforce도 목록에서 여럿을 고치되 한 번에 200개까지다([S8]). HubSpot도 목록에서 내보낸다([H9]) | 보드만 있다. 마감일이나 금액으로 늘어놓을 수 없고, 하나씩 고치며, 내보내기가 없다 | 주간 회의와 담당 변경 때마다 쓴다. 내보내기가 없으면 엑셀로 따로 적기 시작한다. 연락처를 내보낼 수 있는 사람은 정해야 한다 |
| 3 | 기회에 파일 붙이기 | Pipedrive는 거래와 연락처에([P13]), HubSpot은 기록과 활동에([H10]) 파일을 붙인다 | 없다 | 제조업의 문의는 도면과 사양서로 온다. 없으면 메일함을 다시 뒤진다. 파일 둘 곳, 크기 제한, 악성 파일 검사, 백업이 함께 정해져야 해서 1·2번보다 크다. FlowMat의 도면 자리를 쓸 수 있는지 먼저 본다 |
| 4 (건수만 만듦) | 할 일 알림: 아침에 오늘 것과 지난 것을 한 번에 | HubSpot은 할 일마다 알림을 정하고, 그날 할 일을 모은 메일을 평일에 보낸다. 할 일이 없으면 보내지 않는다([H11]) | 화면을 열어야만 안다 | 잊지 않으려고 CRM을 쓴다. 메일을 보내는 일은 지금 범위 밖이라, 메일 없이 되는 것(탭 제목과 차림표의 건수, 브라우저 알림)부터 한다. 창을 닫은 사람에게는 닿지 않는다 |
| 5 (만듦) | 담당자 합치기 | Pipedrive와 HubSpot은 중복 후보를 찾아 주고 합친다. 둘 다 되돌리지 못한다([P8], [H7], [H12]) | 가져올 때 중복을 알리기만 한다. 이미 둘이 된 것은 하나를 안 쓰는 것으로 바꿀 뿐이고, 기록은 나뉜 채 남는다 | 날마다 쓰는 일은 아니지만 두면 늘어난다. 되돌릴 수 없으므로 합치기 전에 무엇이 옮겨지는지 보이고, 누가 무엇을 합쳤는지 남긴다. ERP가 원본인 거래처는 합치지 않는다 |

"지금 우리"는 차례를 정할 때의 모습이다. 2027-01-02까지 1·2·5번을 만들었고(#17, #18, 5번은 이 줄을 고친 PR), 4번은 메일 없이 되는 만큼 만들었다. 남은 것은 모두 정할 것이 먼저다.

- **3번 파일:** 둘 곳과 크기, 검사, 보관 기간. 안은 [ADR-004](adr/ADR-004-deal-files.md)에 있고 아직 제안이다.
- **4번 알림의 나머지:** 창을 닫은 사람에게 보낼 길(메일이나 다른 것). 지금은 내 할 일 가운데 오늘 것과 지난 것의 건수가 차림표와 탭 제목에 보인다.
- **5번에서 뺐던 것:** 단독 모드의 고객 합치기. 아래 "그다음 다섯"의 5번으로 만들었다.

넣지 않은 것:

- **어두운 테마:** 이미 있다(#3).
- **메일·전화 연동, 휴대 전화 앱:** 세 제품을 쓰던 사람이 아쉬워하겠지만 외부 서비스, 비용, 개인정보 검토가 먼저다. 화면은 휴대 전화의 좁은 폭에서도 된다.
- **사용자 정의 항목:** Pipedrive는 회사마다 항목을 더할 수 있다([P14]). 날마다 쓰기보다 처음 정하는 일이고, 항목이 늘면 FlowMat과 나누는 계약도 늘어난다. 처음 쓰는 고객이 꼭 필요한 항목을 말하면 다시 본다.

## 둘째 비교: 국내에서 만나는 제품

2027-01-02에 했다. 읽는 법은 위와 같다: 공개 도움말과 제품 소개만 썼고, 원문이 아니라 그 사이트로 한정한 검색의 요약에서 확인했다. 가입하거나 써 보지 않았다.

| 제품 | 고른 까닭 |
|---|---|
| 이카운트 | ERP를 쓰는 작은 회사가 그 안의 그룹웨어에서 CRM을 만난다. 따로 사지 않아도 되는 상대다 |
| 세일즈맵 | 한국어로 만든 B2B 영업 CRM이다. 도움말이 공개되어 있다 |
| Zoho CRM | 작은 회사가 값으로 고르는 외국 제품이고, 활동과 견적의 도움말이 자세하다 |

다우오피스의 CRM도 보려 했으나 공식 자료를 찾지 못해 뺐다. Dynamics 365 Sales는 작은 제조업체에는 크다고 보고 비교하지 않았다(우리 판단).

| 일 | 그 제품들 | 지금 우리 |
|---|---|---|
| 고객 하나를 한 번에 보기 | 세일즈맵의 회사 화면에는 그 회사의 담당자와 이어진 딜이 보이고([M1]), 딜에서 쓴 노트가 회사의 노트 목록에도 나온다([M2]). Zoho는 끝낸 할 일·전화·만남을 기록마다 모아 보인다([Z1]) | 고객의 화면이 없다. 연락 기록은 기회 하나의 것만 보이고, 담당자는 다른 화면에 있다 |
| 기회 없이 적는 연락과 할 일 | 세일즈맵의 할 일은 딜뿐 아니라 고객과 회사에도 잇는다([M3]). 이카운트는 고객별 상담 이력을 둔다([E1]) | 서버는 받지만 적는 칸이 기회 화면에만 있다 |
| 방문 일정 | 이카운트는 외근과 만남을 달력에 모으고 거래처로 찾는다([E2]). Zoho의 달력은 전화와 만남을 날·주·달로 보인다([Z2]) | 앞으로 할 일이 날짜순 한 줄이다. 어느 날이 비었는지 보이지 않는다 |
| 되풀이하는 할 일 | 이카운트의 일정([E2])과 Zoho의 할 일([Z1])은 되풀이된다. 세일즈맵은 확인 못 함 | 끝낼 때마다 다음 것을 손으로 적는다 |
| 보낸 견적 | 이카운트는 CRM 기록에 견적과 주문을 붙인다([E1]). Zoho의 견적에는 상태와 유효 기한이 있다([Z3]) | 기회에 견적 하나를 잇고 상태를 보인다. 답을 기다린 지 며칠인지는 보이지 않는다 |
| 고객 합치기 | 세일즈맵은 회사를 열 개까지 하나로 합치고 활동·할 일·노트도 옮기며 되돌리지 못한다([M4]). Zoho도 중복을 찾아 합친다([Z4]) | 담당자만 합친다 |

## 그다음 다섯

하루 종일 전화하고 찾아가는 사람의 눈으로 우리 화면을 보고, 얼마나 자주 아쉬울지로 늘어놓았다. 실제로 써 본 사람의 말이 아니라 우리 판단이다. 메일이나 문자를 보내는 것, 외부 서비스, 파일 둘 곳이 필요한 것은 넣지 않았다.

| 차례 | 만들 것 | 누가, 얼마나 자주 | 지금 우리 | 다 된 때 |
|---|---|---|---|---|
| 1 (만듦) | 고객 한 화면: 담당자와 전화번호, 진행 중인 기회, 남은 할 일, 지난 연락, 끝난 거래 | 영업 담당자가 전화를 걸거나 받을 때마다, 찾아가기 직전에 휴대 전화로 | 기회 화면을 하나씩 열고 담당자 화면을 따로 연다. 기회가 없는 고객과의 통화는 적을 곳이 없다 | 찾기, 기회, 담당자, 오늘 할 일에서 고객 이름을 누르면 열린다. 기회 없이도 연락과 다음 할 일을 적는다. ERP의 거래처와 단독 모드의 고객에서 똑같이 되고, ERP의 거래처는 고치지 않는다 |
| 2 (만듦) | 한 주 계획: 월요일부터 날마다의 할 일 | 영업 담당자가 주초에 한 번, 날마다 퇴근 전에 | "앞으로 할 일"이 한 줄이라 몰린 날과 빈 날이 안 보인다 | 한 주를 날짜별로 보고 다른 주로 옮겨 간다. 할 일을 다른 날로 옮기는 것이 키보드로도 된다. 390px에서는 날이 세로로 이어진다 |
| 3 (만듦) | 답을 기다리는 견적: 제안 단계에 들어간 뒤 연락이 없는 기회 | 영업 담당자와 팀장이 한 주에 한두 번 | 14일 동안 연락이 없으면 모두 똑같이 표시한다. 견적을 낸 것인지 구분하지 않는다 | 제안한 지 며칠인지를 오래된 것부터 보이고, 거기서 바로 다시 연락한 것을 적는다. 견적이 없는 단독 모드에서도 단계만으로 된다 |
| 4 (만듦) | 되풀이하는 연락: 기존 고객에게 다달이 하는 전화나 방문 | 기존 고객을 맡은 사람이 한 주에 몇 번 | 끝낼 때 다음 것을 잊으면 그 고객은 어느 목록에도 나오지 않는다 | 할 일에 주기를 정하면, 끝낼 때 다음 날짜의 할 일이 함께 생긴다. 주기를 그만둘 수 있다 |
| 5 (만듦) | 단독 모드의 고객 합치기 | 자료를 맡은 사람이 한 달에 한 번쯤, CSV로 가져온 뒤에 | 하나를 끄면 기록이 나뉜 채 남는다 | 옮길 기회·연락·담당자의 수를 먼저 보이고, 합친 기록을 남긴다. ERP의 거래처에는 없다 |

"지금 우리"는 차례를 정할 때의 모습이다. 1번은 이 줄을 더한 PR에서 만들었다. 지난 연락은 스무 건씩 읽고, 끝난 기회는 다섯 건까지 먼저 보인다. 나머지는 눌러서 더 본다. 단계나 금액이 바뀐 기록은 기회 화면에만 둔다. 2번은 오늘 할 일의 "한 주로 보기"다. 끝내지 않은 할 일만 보이고, 날짜가 지난 것과 날짜가 없는 것을 그 주의 날로 옮겨 놓을 수 있다. 오늘부터 뒤의 날에는 “할 일 더하기”가 있어, 빈 날에서도 고객이나 진행 중인 기회를 골라 그 날의 할 일을 적는다. 할 일은 여전히 연락 기록에 딸려서, 계획만 적어도 오늘 날짜의 기록 한 줄이 남고 마지막 연락으로 센다. 전화번호의 내선(내선, ext, #, 온전한 국내 번호 뒤에 하이픈으로 붙은 한 묶음)은 걸지 않고 번호 옆에 보인다. `tel:` 링크의 쉼표(잠시 멈춤)는 표준에 없고 교환기가 받기까지 걸리는 시간도 알 수 없어 쓰지 않는다. 3번은 영업 단계의 "답 기다리는 제안"이다. 제안하거나 마지막으로 연락한 지 7일이 지나면 나오고, 연락을 적으면 빠졌다가 7일 뒤 다시 나온다(7일은 우리 판단). 제안한 날은 단계가 바뀐 기록에서만 읽고, 기록이 없으면 "모름"이다. 확정된 견적은 답이 온 것이라 뺀다. 4번은 할 일을 적거나 미룰 때 고르는 "되풀이"(매주, 2주마다, 매달, 3달마다)다. 날짜는 되풀이를 시작한 날에서 세므로, 하루 옮기거나 늦게 끝내도 그다음 날짜는 밀리지 않고, 31일에 시작한 것은 짧은 달의 마지막 날을 거쳐 31일로 돌아온다. 놓친 차례는 쌓지 않는다. 기회가 없는 할 일은 지금처럼 끝낸 사람이 다음 것을 맡는다. 5번은 고객 화면의 "합치기"다. 기회·담당자·연락 기록을 모두 옮기고, 합쳐진 고객은 지우지 않고 남겨 그 주소를 남은 고객으로 잇는다. 옛 이름과 번호로 찾아도 남은 고객이 나온다. 같은 사람인 담당자 둘은 그대로 두고 담당자 합치기에 맡긴다.

2번을 1번 뒤에 둔 것은 계획에서 누른 고객이 열릴 곳이 먼저 있어야 해서다. 5번은 가장 드물고 되돌릴 수 없어 끝에 둔다.

넣지 않은 것: 명함 읽기, 지도와 방문 경로, 달력 연동, 자동으로 보내는 메일과 문자(모두 외부 서비스나 비용이 먼저다), 견적서 만들기(ERP의 일이다).

둘째 비교에서 확인하지 못한 것: 링크한 쪽의 원문, 이카운트 CRM의 한국어 도움말(제품 소개로만 보았다), Zoho의 고객 화면 구성, 세 제품의 휴대 전화 화면과 요금.

## 확인하지 못한 것

- 링크한 모든 쪽의 원문(위 "읽는 법")
- 세 제품의 키보드 조작, 화면 읽기 프로그램 지원, 어두운 테마
- Salesforce의 찾기·파일·알림, HubSpot의 찾기와 여럿 고치기(다음 다섯에서 그 칸에 적지 않은 까닭이다)
- 휴대 전화 앱과 끊긴 상태에서 쓰기
- 지금 요금과 요금제별 제한
- 둘째 비교에서 확인하지 못한 것은 그 절에 적었다

## 자료

| 표시 | 쪽 |
|---|---|
| S1 | [Move an Opportunity to the Next Stage][S1] |
| S2 | [Visualize Success with Path and Kanban][S2] |
| S3 | [Manage Activities with the Activity Timeline][S3] |
| S4 | [Considerations for Changing a Record's Owner][S4] |
| S5 | [Opportunity Fields][S5] |
| S6 | [Manage Opportunity Stage to Forecast Category Mappings][S6] |
| S7 | [Prevent Duplicate Data in Salesforce][S7] |
| S8 | [Considerations for Inline Editing in a List View][S8] |
| H1 | [Set up and manage object pipelines][H1] |
| H2 | [Manage your CRM database][H2] |
| H3 | [Filter tasks and manage task views][H3] |
| H4 | [Review sales activity in the sales workspace][H4] |
| H5 | [HubSpot's default deal properties][H5] |
| H6 | [Set validation rules for a property][H6] |
| H7 | [Merge records][H7] |
| H8 | [Set up rules for object pipelines][H8] |
| H9 | [Export records][H9] |
| H10 | [Add and remove attachments from records][H10] |
| H11 | [Set up task reminders and daily task digest emails][H11] |
| H12 | [Manage duplicate records][H12] |
| P1 | [Can I change the order of my deals in the Pipeline View?][P1] |
| P2 | [The Rotting feature][P2] |
| P3 | [Pipeline view: manage deals lifecycle][P3] |
| P4 | [The deal forecast view: revenue projection][P4] |
| P5 | [Lost reasons][P5] |
| P6 | [Importing Data into Pipedrive with Spreadsheets][P6], [Importing: errors and skip files](https://support.pipedrive.com/en/article/importing-errors-and-skip-files) |
| P7 | [How does the Merge Duplicates feature identify duplicates?][P7] |
| P8 | [Merge Duplicates][P8] |
| P9 | [Required fields][P9] |
| P10 | [Search: finding what you need][P10] |
| P11 | [List view: filter and bulk edit items][P11] |
| P12 | [Exporting data from Pipedrive][P12] |
| P13 | [How can I upload a file to a lead, a deal or a contact?][P13] |
| P14 | [Custom fields][P14] |
| E1 | [Customer relationship management][E1] |
| E2 | [Schedule management software][E2] |
| M1 | [컨택][M1] |
| M2 | [노트][M2] |
| M3 | [TODO][M3] |
| M4 | [병합][M4] |
| Z1 | [Activities][Z1], [Setting recurring tasks and reminders](https://help.zoho.com/portal/en/community/topic/setting-recurring-tasks-and-reminders-are-enhanced-in-zoho-crm) |
| Z2 | [Calendar Management][Z2] |
| Z3 | [Standard Fields in Quotes][Z3] |
| Z4 | [Merging Duplicate Records][Z4] |

검색 요약은 여러 쪽을 함께 줄인 것이라, 한 사실이 표시한 쪽이 아니라 같은 사이트의 이웃한 쪽에 있을 수 있다.

[S1]: https://help.salesforce.com/s/articleView?id=sf.opp_move_next_stage.htm&language=en_US&type=5
[S2]: https://trailhead.salesforce.com/content/learn/modules/leads_opportunities_lightning_experience/visualize-success-with-path-and-kanban
[S3]: https://help.salesforce.com/s/articleView?id=sf.lex_pro_tips_activity_timeline.htm&language=en_US&type=5
[S4]: https://help.salesforce.com/s/articleView?language=en_US&id=xcloud.account_owner_transfer.htm&type=5
[S5]: https://help.salesforce.com/s/articleView?language=en_US&id=sales.opp_fields.htm&type=5
[S6]: https://help.salesforce.com/s/articleView?id=sales.faq_forecasts_category_mapping.htm&language=en_US&type=5
[S7]: https://trailhead.salesforce.com/content/learn/modules/sales_admin_duplicate_management/sales_admin_duplicate_management_unit_2
[S8]: https://help.salesforce.com/s/articleView?language=en_US&id=xcloud.basics_customviews_lv_lex_considerations.htm&type=5
[H1]: https://knowledge.hubspot.com/crm-deals/set-up-and-customize-your-deal-pipelines-and-deal-stages
[H2]: https://knowledge.hubspot.com/get-started/manage-your-crm-database
[H3]: https://knowledge.hubspot.com/tasks/filter-tasks-and-manage-task-views
[H4]: https://knowledge.hubspot.com/prospecting/review-sales-activity-in-the-sales-workspace
[H5]: https://knowledge.hubspot.com/properties/hubspots-default-deal-properties
[H6]: https://knowledge.hubspot.com/properties/set-validation-rules-for-properties
[H7]: https://knowledge.hubspot.com/records/merge-records
[H8]: https://knowledge.hubspot.com/object-settings/set-up-rules-for-deal-pipelines
[H9]: https://knowledge.hubspot.com/import-and-export/export-records
[H10]: https://knowledge.hubspot.com/records/add-and-remove-attachments-from-records
[H11]: https://knowledge.hubspot.com/tasks/task-reminders-and-daily-digest
[H12]: https://knowledge.hubspot.com/records/manage-duplicate-records
[P1]: https://support.pipedrive.com/hc/en-us/articles/115001106589-Can-I-change-the-order-of-my-deals-in-the-Pipeline-View-
[P2]: https://support.pipedrive.com/en/article/the-rotting-feature
[P3]: https://support.pipedrive.com/en/article/pipeline-view
[P4]: https://support.pipedrive.com/en/article/the-forecast-view-revenue-projection
[P5]: https://support.pipedrive.com/en/article/lost-reasons
[P6]: https://support.pipedrive.com/en/article/importing-data-into-pipedrive-with-spreadsheets
[P7]: https://support.pipedrive.com/en/article/how-does-the-merge-duplicates-feature-identify-duplicates-in-pipedrive
[P8]: https://support.pipedrive.com/en/article/merge-duplicates
[P9]: https://support.pipedrive.com/en/article/required-fields
[P10]: https://support.pipedrive.com/en/article/search-finding-what-you-need
[P11]: https://support.pipedrive.com/en/article/bulk-editing-and-filtering
[P12]: https://support.pipedrive.com/en/article/exporting-data-from-pipedrive
[P13]: https://support.pipedrive.com/en/article/how-can-i-upload-a-file-to-a-deal-or-a-contact
[P14]: https://support.pipedrive.com/en/article/custom-fields
[E1]: https://www.ecount.com/us/ecount/product/groupware_crm
[E2]: https://www.ecount.com/us/ecount/product/groupware_schedule-management
[M1]: https://docs.salesmap.kr/contact/contact
[M2]: https://docs.salesmap.kr/note/note
[M3]: https://docs.salesmap.kr/task/todo
[M4]: https://docs.salesmap.kr/contact/contact/merge
[Z1]: https://help.zoho.com/portal/en/kb/crm/sales-force-automation/activities/articles/activities
[Z2]: https://help.zoho.com/portal/en/kb/crm/collaborate-and-increase-team-productivity/calendar-management/articles/manage-calendar
[Z3]: https://help.zoho.com/portal/en/kb/crm/manage-inventory/quotes/articles/standard-fields-quotes
[Z4]: https://help.zoho.com/portal/en/kb/crm/manage-crm-data/duplication-management/articles/merge-duplicate-record
