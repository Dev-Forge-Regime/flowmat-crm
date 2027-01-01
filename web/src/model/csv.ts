/** The file's text. Korean Excel saves "CSV" in its own code page (CP949) and "CSV UTF-8" in UTF-8; both are read. */
export function decodeCsv(bytes: ArrayBuffer): string {
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes)
  } catch {
    return new TextDecoder('euc-kr').decode(bytes)
  }
}

/** The cells of a comma, semicolon or tab separated text, by its first line; quoted cells may hold any of them, and line breaks. */
export function parseCsv(text: string): string[][] {
  const first = text.split(/\r?\n/, 1)[0]
  const separator = [',', '\t', ';'].reduce((best, one) => first.split(one).length > first.split(best).length ? one : best)
  const rows: string[][] = [[]]
  let cell = ''
  let quoted = false
  const endCell = () => { rows[rows.length - 1].push(cell.trim()); cell = '' }
  for (let i = 0; i < text.length; i++) {
    const at = text[i]
    if (quoted) {
      if (at !== '"') cell += at
      else if (text[i + 1] === '"') { cell += at; i++ } else quoted = false
    } else if (at === '"' && !cell.trim()) { cell = ''; quoted = true } else if (at === separator) endCell()
    else if (at === '\n') { endCell(); rows.push([]) } else if (at !== '\r') cell += at
  }
  endCell()
  return rows
}

export interface Column {
  key: string
  name: string
  /** Other headings it is known by, without spaces. */
  also: string[]
  required?: boolean
}

export const CONTACT_COLUMNS: Column[] = [
  { key: 'partnerName', name: '거래처', also: ['고객', '고객명', '거래처명', '회사', '회사명', '업체', '업체명'], required: true },
  { key: 'contactName', name: '이름', also: ['담당자', '담당자명', '성명'], required: true },
  { key: 'jobTitle', name: '직함', also: ['직책', '직급'] },
  { key: 'phone', name: '전화', also: ['전화번호', '휴대폰', '휴대전화', '핸드폰', '연락처'] },
  { key: 'email', name: '메일', also: ['이메일', '이메일주소', '메일주소', 'email', 'e-mail'] },
  { key: 'note', name: '메모', also: ['비고'] },
]

export const CUSTOMER_COLUMNS: Column[] = [
  { key: 'customerName', name: '이름', also: ['고객', '고객명', '거래처', '거래처명', '회사', '회사명', '업체명', '상호'], required: true },
  { key: 'businessNumber', name: '사업자번호', also: ['사업자등록번호'] },
  { key: 'phone', name: '전화', also: ['전화번호', '대표전화', '연락처'] },
  { key: 'email', name: '메일', also: ['이메일', '이메일주소', '메일주소', 'email', 'e-mail'] },
]

export interface FileRow {
  /** Where it is in the file, counting the heading as 1, as a spreadsheet does. */
  line: number
  cells: Record<string, string>
}

/** The rows under the headings, empty ones left out; or what is missing. Columns not known are named, so nothing goes unseen. */
export function readRows(table: string[][], columns: Column[]): { rows: FileRow[]; ignored: string[] } | { problem: string } {
  const plain = (heading: string) => heading.replace(/[\s\uFEFF*]/g, '').toLowerCase()
  const headings = (table[0] ?? []).map(plain)
  const places = columns.map((column) => ({ column, at: headings.findIndex((one) => one === column.name || column.also.includes(one)) }))
  const missing = places.filter((one) => one.at < 0 && one.column.required).map((one) => one.column.name)
  if (missing.length) return { problem: `첫 줄에서 ${missing.map((one) => `“${one}”`).join(', ')} 칸을 찾지 못했습니다.` }
  const rows = table.map((cells, i) => ({ line: i + 1, cells: Object.fromEntries(places.filter((one) => one.at >= 0).map((one) => [one.column.key, cells[one.at] ?? ''])) }))
    .slice(1).filter((_, i) => table[i + 1].some(Boolean))
  if (!rows.length) return { problem: '첫 줄 아래에 가져올 줄이 없습니다.' }
  if (rows.length > 1000) return { problem: `한 번에 1,000줄까지입니다. 이 파일은 ${rows.length.toLocaleString('ko-KR')}줄입니다. 나누어 가져오세요.` }
  return { rows, ignored: (table[0] ?? []).filter((heading, i) => heading && !places.some((one) => one.at === i)) }
}

/** An empty file with the headings, which Excel opens in Korean thanks to the mark at its start. */
export function templateHref(columns: Column[]): string {
  return `data:text/csv;charset=utf-8,${encodeURIComponent(`\uFEFF${columns.map((one) => one.name).join(',')}\r\n`)}`
}

/**
 * A cell for a file a spreadsheet opens: quoted where it must be, and never read as a formula. A text that starts like one, which someone
 * may have typed into a title to run on the reader's machine, gets a ' before it.
 */
export function csvCell(value: string | number | null): string {
  if (typeof value === 'number') return String(value)
  const text = value ?? ''
  const safe = /^[\s]*[=+\-@\uFF1D\uFF0B\uFF0D\uFF20]|^[\t\r\n]/.test(text) ? `'${text}` : text
  return /[",\r\n\t;']/.test(safe) ? `"${safe.replaceAll('"', '""')}"` : safe
}

/** With the mark that makes Excel read it as Korean. */
export function csvFile(rows: (string | number | null)[][]): string {
  return `\uFEFF${rows.map((row) => row.map(csvCell).join(',')).join('\r\n')}\r\n`
}
