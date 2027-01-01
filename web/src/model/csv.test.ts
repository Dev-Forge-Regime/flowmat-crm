import { expect, it } from 'vitest'
import { CONTACT_COLUMNS, CUSTOMER_COLUMNS, csvCell, csvFile, decodeCsv, parseCsv, readRows } from './csv'

it('reads UTF-8 and the code page of Korean Excel', () => {
  expect(decodeCsv(new TextEncoder().encode('이름').buffer as ArrayBuffer)).toBe('이름')
  expect(decodeCsv(new Uint8Array([0xc0, 0xcc, 0xb8, 0xa7]).buffer)).toBe('이름')
})

it('splits cells, quoted ones whole', () => {
  expect(parseCsv('a,b\r\n"x, ""y""\nz", 2 \r\n')).toEqual([['a', 'b'], ['x, "y"\nz', '2'], ['']])
  expect(parseCsv('a\tb\n1,5\t2')).toEqual([['a', 'b'], ['1,5', '2']])
  expect(parseCsv('a;b\n1;2')).toEqual([['a', 'b'], ['1', '2']])
})

it('finds the columns by their headings and keeps the line of each row', () => {
  const read = readRows(parseCsv('\uFEFF성명,회사 명,지역,휴대폰\n김민지,한빛기계,부산,010-1\n,,,\n이도윤,다온전자\n'), CONTACT_COLUMNS)
  expect(read).toEqual({ ignored: ['지역'], rows: [
    { line: 2, cells: { contactName: '김민지', partnerName: '한빛기계', phone: '010-1' } },
    { line: 4, cells: { contactName: '이도윤', partnerName: '다온전자', phone: '' } }] })
})

it('says what is missing', () => {
  expect(readRows(parseCsv('전화\n1'), CONTACT_COLUMNS)).toEqual({ problem: expect.stringContaining('“거래처”, “이름”') })
  expect(readRows(parseCsv('상호\n'), CUSTOMER_COLUMNS)).toEqual({ problem: expect.stringContaining('가져올 줄이 없습니다') })
  expect(readRows([['상호'], ...Array.from({ length: 1001 }, () => ['x'])], CUSTOMER_COLUMNS)).toEqual({ problem: expect.stringContaining('1,001줄') })
})

it('writes cells that a spreadsheet reads as text, not as a formula', () => {
  for (const text of ['=1+1', '+82 10', '-5', '@sum(a1)', ' =1', '\t=1', '＝1']) expect(csvCell(text)).toMatch(/^"'/)
  expect(csvCell('브래킷 3종')).toBe('브래킷 3종')
  expect(csvCell('2027-01-31')).toBe('2027-01-31')
  expect(csvCell('a, "b"\nc')).toBe('"a, ""b""\nc"')
  expect(csvCell(-5)).toBe('-5')
  expect(csvCell(null)).toBe('')
  expect(parseCsv(csvFile([['제목', '금액'], ['a,"b', 1000]]).slice(1))).toEqual([['제목', '금액'], ['a,"b', '1000'], ['']])
})
