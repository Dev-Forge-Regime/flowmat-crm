/** The service answers in English, as FlowMat does; what a person can meet on these screens is said in Korean here. */
const KNOWN: [RegExp, string][] = [
  [/^The (opportunity|contact|customer) changed since/, '그사이 다른 사람이 고쳤습니다. 지금 내용을 다시 불러왔으니 확인하고 다시 하세요.'],
  [/^This record was changed/, '그사이 다른 사람이 고쳤습니다. 지금 내용을 확인하고 다시 하세요.'],
  [/^Nothing was changed, as these changed since the list was read: (.+)/, '그사이 바뀐 기회가 있어 하나도 고치지 않았습니다: $1. 지금 내용을 다시 불러왔으니 확인하고 다시 하세요.'],
  [/^The customer (.+) was merged into/, '$1: 다른 고객에 합쳐진 고객입니다. 남은 고객을 쓰세요.'],
  [/^The customer (.+) has another merged into it/, '$1: 다른 고객을 이미 합친 고객입니다. 그 고객을 남기는 쪽으로 합치세요.'],
  [/^(.+) was merged into (.+); use that one/, '$1 담당자는 다른 담당자와 합쳐졌습니다. 남은 담당자를 쓰세요.'],
  [/has another contact merged into it/, '다른 담당자를 이미 합친 사람입니다. 그 사람을 남기는 쪽으로 합치세요.'],
  [/^This request was saved before/, '앞서 보낸 것이 이미 저장되어 있습니다. 목록에서 확인하고, 고친 내용을 새로 넣으려면 다시 누르세요.'],
  [/^Project write access/, '이 프로젝트를 고칠 권한이 없습니다. 보기만 할 수 있습니다.'],
  [/edition leaves out ERP/, '이 프로젝트는 영업 관리를 켜지 않았습니다. 프로젝트 소유자가 설정에서 켤 수 있습니다.'],
  [/^phone is digits/, '전화번호는 숫자, 빈칸, +, -, 괄호로 6~30자입니다.'],
  [/^email is like/, '메일 주소는 name@example.com 모양입니다.'],
  [/^(.+) has a quote for its customer/, '견적이 이어진 기회라 고객을 바꿀 수 없습니다.'],
  [/^(.+) is not a customer/, '고객으로 표시된 거래처만 고를 수 있습니다.'],
  [/^Line (\d+): choose an item/, '$1번째 줄의 품목을 이 프로젝트에서 찾지 못했습니다. 다시 고르세요.'],
  [/^(.+) is already a customer/, '$1: 이미 있는 고객입니다. 꺼져 있으면 목록에서 켜세요.'],
  [/^businessNumber is ten digits/, '사업자번호는 숫자 열 자리입니다.'],
  [/does not pass its check digit/, '사업자번호가 맞지 않습니다. 사업자등록증과 대조하세요.'],
  [/^Customers are kept in the ERP/, '고객은 ERP에서 고칩니다.'],
  [/^This next step is done already/, '이미 끝낸 할 일입니다.'],
  [/^Choose a member of this project/, '이 프로젝트의 구성원에게만 맡길 수 있습니다.'],
  [/^Choose a contact at/, '그 고객의 담당자를 고르세요.'],
]

const BY_STATUS: Record<number, string> = {
  400: '보낸 내용을 확인하세요.',
  401: '로그인이 끝났습니다. 다시 로그인하세요.',
  403: '권한이 없습니다.',
  404: '찾지 못했습니다. 지워졌거나 주소가 다릅니다.',
  409: '그사이 내용이 바뀌었습니다. 다시 불러와 확인하세요.',
  502: 'FlowMat이 답하지 않습니다. 잠시 뒤 다시 시도하세요.',
}

const IN_ROWS: [RegExp, string][] = [
  [/^No partner in use is called (.+)\.$/, '“$1” 거래처를 찾지 못했습니다. 이름을 확인하거나 먼저 만드세요.'],
  [/^partnerName is required/, '거래처가 비었습니다.'],
  [/^Name the (contact|customer)/, '이름이 비었습니다.'],
  [/^(.+) has the same business number/, '“$1”에 같은 사업자번호가 있습니다. 같은 고객이 아닌지 확인하세요.'],
  [/must be at most (\d+) characters/, '$1자를 넘는 칸이 있습니다.'],
]

/** What an import says of one row. */
export function importMessage(message: string): string {
  for (const [pattern, korean] of [...IN_ROWS, ...KNOWN]) {
    const found = message.match(pattern)
    if (found) return korean.replace('$1', found[1] ?? '')
  }
  return message
}

/** What to show; a message not known here follows in its own words, so nothing is hidden. */
export function koreanMessage(status: number, message: string | null): string {
  for (const [pattern, korean] of KNOWN) {
    const found = message?.match(pattern)
    if (found) return korean.replace('$1', found[1] ?? '')
  }
  const general = BY_STATUS[status] ?? '요청을 끝내지 못했습니다. 잠시 뒤 다시 시도하세요.'
  return status === 400 && message ? `${general} (${message})` : general
}
